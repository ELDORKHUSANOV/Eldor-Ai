package uz.eldor.ai.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class InfoServiceException(message: String) : Exception(message)

/* ======================= Ob-havo: Open-Meteo (kalitsiz, bepul) ======================= */

@Serializable
data class GeoResult(val results: List<GeoPlace>? = null)

@Serializable
data class GeoPlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    val admin1: String? = null,
)

@Serializable
data class ForecastResponse(
    val current: CurrentWeather? = null,
    val daily: DailyWeather? = null,
)

@Serializable
data class CurrentWeather(
    val time: String? = null,
    @SerialName("temperature_2m") val temperature: Double? = null,
    @SerialName("apparent_temperature") val apparent: Double? = null,
    @SerialName("relative_humidity_2m") val humidity: Double? = null,
    @SerialName("wind_speed_10m") val wind: Double? = null,
    @SerialName("weather_code") val code: Int? = null,
)

@Serializable
data class DailyWeather(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m_max") val max: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min") val min: List<Double?> = emptyList(),
    @SerialName("weather_code") val code: List<Int?> = emptyList(),
    @SerialName("precipitation_probability_max") val rainChance: List<Int?> = emptyList(),
)

data class WeatherReport(val place: String, val forecast: ForecastResponse)

@Singleton
class WeatherService @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
) {
    private suspend fun get(url: okhttp3.HttpUrl): String = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                if (!res.isSuccessful) throw InfoServiceException("Ob-havo xizmati javob bermadi (HTTP ${res.code}).")
                res.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw InfoServiceException("Ob-havo xizmatiga ulanib bo'lmadi. Internetni tekshiring.")
        }
    }

    suspend fun geocode(city: String): GeoPlace? {
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", city)
            .addQueryParameter("count", "1")
            .addQueryParameter("language", "ru")
            .build()
        return json.decodeFromString(GeoResult.serializer(), get(url)).results?.firstOrNull()
    }

    suspend fun forecast(lat: Double, lon: Double): ForecastResponse {
        val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", lat.toString())
            .addQueryParameter("longitude", lon.toString())
            .addQueryParameter("current", "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m")
            .addQueryParameter("daily", "temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max")
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("forecast_days", "3")
            .addQueryParameter("wind_speed_unit", "ms")
            .build()
        return json.decodeFromString(ForecastResponse.serializer(), get(url))
    }

    suspend fun byCity(city: String): WeatherReport {
        val place = geocode(city) ?: throw InfoServiceException("\"$city\" shahri topilmadi.")
        return WeatherReport(listOfNotNull(place.name, place.country).joinToString(", "), forecast(place.latitude, place.longitude))
    }

    companion object {
        /** WMO ob-havo kodlarining o'zbekcha tavsifi. */
        fun describe(code: Int?): String = when (code) {
            0 -> "ochiq osmon"
            1 -> "asosan ochiq"
            2 -> "qisman bulutli"
            3 -> "bulutli"
            45, 48 -> "tuman"
            51, 53, 55 -> "mayda yomg'ir"
            56, 57 -> "muzlovchi mayda yomg'ir"
            61 -> "yengil yomg'ir"
            63 -> "yomg'ir"
            65 -> "kuchli yomg'ir"
            66, 67 -> "muzlovchi yomg'ir"
            71 -> "yengil qor"
            73 -> "qor"
            75 -> "kuchli qor"
            77 -> "qor donalari"
            80, 81 -> "jala"
            82 -> "kuchli jala"
            85, 86 -> "qor yog'ishi"
            95 -> "momaqaldiroq"
            96, 99 -> "do'l bilan momaqaldiroq"
            else -> "noma'lum"
        }
    }
}

/* ======================= Valyuta: O'zbekiston Markaziy banki ======================= */

@Serializable
data class CbuRate(
    @SerialName("Ccy") val code: String,
    @SerialName("CcyNm_UZ") val nameUz: String? = null,
    @SerialName("Nominal") val nominal: String = "1",
    @SerialName("Rate") val rate: String,
    @SerialName("Date") val date: String? = null,
)

data class ConversionResult(val amount: Double, val from: String, val to: String, val result: Double, val date: String?)

@Singleton
class CurrencyService @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
) {
    private var cache: Pair<Long, List<CbuRate>>? = null

    suspend fun rates(): List<CbuRate> = withContext(Dispatchers.IO) {
        cache?.let { (time, list) -> if (System.currentTimeMillis() - time < 30 * 60_000L) return@withContext list }
        val body = try {
            http.newCall(Request.Builder().url(CBU_URL).get().build()).execute().use { res ->
                if (!res.isSuccessful) throw InfoServiceException("Markaziy bank xizmati javob bermadi (HTTP ${res.code}).")
                res.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw InfoServiceException("Valyuta kurslarini olib bo'lmadi. Internetni tekshiring.")
        }
        val list = json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(CbuRate.serializer()), body)
        cache = System.currentTimeMillis() to list
        list
    }

    /** UZS uchun 1 birlik qiymati so'mda. */
    private fun uzsPerUnit(code: String, rates: List<CbuRate>): Double {
        if (code == "UZS") return 1.0
        val r = rates.firstOrNull { it.code.equals(code, true) } ?: throw InfoServiceException("$code valyutasi topilmadi.")
        val rate = r.rate.replace(',', '.').toDoubleOrNull() ?: throw InfoServiceException("$code kursi noto'g'ri.")
        val nominal = r.nominal.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
        return rate / nominal
    }

    suspend fun convert(amount: Double, from: String, to: String): ConversionResult {
        val list = rates()
        val f = normalizeCode(from)
        val t = normalizeCode(to)
        val result = amount * uzsPerUnit(f, list) / uzsPerUnit(t, list)
        return ConversionResult(amount, f, t, result, list.firstOrNull()?.date)
    }

    companion object {
        const val CBU_URL = "https://cbu.uz/uz/arkhiv-kursov-valyut/json/"

        fun normalizeCode(value: String): String = when (value.trim().lowercase()) {
            "so'm", "som", "sum", "so‘m", "uzs", "сум" -> "UZS"
            "dollar", "usd", "$", "доллар" -> "USD"
            "yevro", "evro", "euro", "eur", "€", "евро" -> "EUR"
            "rubl", "rub", "рубль", "₽" -> "RUB"
            "tenge", "kzt", "тенге" -> "KZT"
            "funt", "gbp", "£" -> "GBP"
            "yuan", "cny", "юань" -> "CNY"
            "lira", "try" -> "TRY"
            else -> value.trim().uppercase()
        }
    }
}
