package uz.eldor.ai.services.commands

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Joylashuv faqat foydalanuvchi so'raganda aniqlanadi; fon kuzatuvi yo'q. Google Play xizmatlarisiz LocationManager ishlatiladi. */
@Singleton
class LocationProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun current(): Location? {
        if (!hasPermission()) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (provider in providers.take(2)) {
                val loc = withTimeoutOrNull(10_000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        lm.getCurrentLocation(provider, signal, context.mainExecutor) { cont.resume(it) }
                    }
                }
                if (loc != null) return loc
            }
        }
        return providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }

    @Suppress("DEPRECATION")
    suspend fun address(location: Location): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            Geocoder(context, Locale("uz")).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()?.let { a ->
                listOfNotNull(a.thoroughfare, a.subLocality, a.locality ?: a.subAdminArea, a.adminArea, a.countryName)
                    .distinct().joinToString(", ")
            }
        }.getOrNull()
    }
}

@Singleton
class LocationCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val location: LocationProvider,
    private val launcher: IntentLauncher,
) : CommandModule {

    override val functions = listOf(
        CommandFunction(
            name = "get_current_location",
            description = "Foydalanuvchining hozirgi joylashuvi (manzil va koordinatalar). Faqat foydalanuvchi so'raganda chaqiring.",
            parameters = schema(),
            permissions = listOf(Manifest.permission.ACCESS_COARSE_LOCATION),
            execute = {
                val loc = location.current()
                if (loc == null) {
                    CommandResult.fail("Joylashuvni aniqlab bo'lmadi. Joylashuv xizmati (GPS) yoqilganini tekshiring.")
                } else {
                    val addr = location.address(loc)
                    CommandResult.ok(
                        "Joriy joylashuv: " + (addr ?: "%.5f, %.5f".format(Locale.US, loc.latitude, loc.longitude)),
                        buildJsonObject {
                            put("latitude", loc.latitude)
                            put("longitude", loc.longitude)
                            put("accuracy_m", loc.accuracy.toInt())
                            addr?.let { put("address", it) }
                        },
                    )
                }
            },
        ),
        CommandFunction(
            name = "navigate_to",
            description = "Navigatsiya ilovasini (Google Maps, Yandex va h.k.) berilgan manzilga yo'nalish bilan ochadi.",
            parameters = schema {
                string("destination", "Manzil yoki joy nomi", required = true)
                string("mode", "Harakat turi", enum = listOf("driving", "walking", "transit"))
            },
            validate = { if (it.str("destination") == null) "destination bo'sh" else null },
            execute = { args ->
                val dest = args.str("destination")!!
                val modeChar = when (args.str("mode")) { "walking" -> "w"; "transit" -> "r"; else -> "d" }
                val google = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(dest)}&mode=$modeChar"))
                    .setPackage("com.google.android.apps.maps")
                val intent = if (launcher.canHandle(google)) google
                else Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(dest)}"))
                launcher.launch(intent, "Yo'nalish: $dest").toResult("\"$dest\" manziliga navigatsiya ochildi.")
            },
        ),
    )
}
