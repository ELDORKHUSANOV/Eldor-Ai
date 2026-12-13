package uz.eldor.ai.services.commands

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.TextMatch
import uz.eldor.ai.core.common.Uz
import javax.inject.Inject
import javax.inject.Singleton

data class ContactInfo(val name: String, val number: String)

/** Contacts Provider orqali kontakt qidirish. Qarindoshlik so'zlari (onam, otam...) uchun sinonimlar bor. */
@Singleton
class ContactsHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun all(): List<ContactInfo> {
        val result = mutableListOf<ContactInfo>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val number = c.getString(1) ?: continue
                result += ContactInfo(name, number)
            }
        }
        return result.distinctBy { it.name + it.number.filter(Char::isDigit) }
    }

    /** Nom bo'yicha eng mos kontaktlar (bir nechta bo'lishi mumkin). */
    fun search(query: String): List<ContactInfo> {
        if (!hasPermission()) return emptyList()
        val contacts = all()
        val variants = (listOf(query) + (KINSHIP[TextMatch.stripSuffix(query)] ?: emptyList())).distinct()
        val scored = contacts.map { c -> c to variants.maxOf { v -> TextMatch.score(v, c.name) } }
            .filter { it.second >= 60 }
        if (scored.isEmpty()) return emptyList()
        val top = scored.maxOf { it.second }
        return scored.filter { it.second == top }.map { it.first }.distinctBy { it.number.filter(Char::isDigit) }.take(5)
    }

    companion object {
        fun looksLikeNumber(value: String): Boolean {
            val digits = value.count(Char::isDigit)
            return digits >= 3 && value.all { it.isDigit() || it in "+-() " }
        }

        private val MOTHER = listOf("onam", "ona", "oyim", "oyijon", "onajon", "mama", "mamam", "ойим", "мама", "мамочка", "mom", "mother")
        private val FATHER = listOf("otam", "ota", "dadam", "dada", "dadajon", "otajon", "папа", "dad", "father")
        val KINSHIP: Map<String, List<String>> = buildMap {
            MOTHER.forEach { put(it, MOTHER) }
            FATHER.forEach { put(it, FATHER) }
            listOf("akam", "aka", "akajon", "брат").forEach { put(it, listOf("akam", "aka", "akajon", "брат")) }
            listOf("opam", "opa", "opajon", "сестра").forEach { put(it, listOf("opam", "opa", "opajon", "сестра")) }
            listOf("ukam", "uka", "ukajon").forEach { put(it, listOf("ukam", "uka", "ukajon")) }
            listOf("singlim", "singil").forEach { put(it, listOf("singlim", "singil")) }
            listOf("xotinim", "rafiqam", "jonim", "жена").forEach { put(it, listOf("xotinim", "rafiqam", "jonim", "жена")) }
            listOf("erim", "turmush o'rtog'im", "муж").forEach { put(it, listOf("erim", "муж")) }
            listOf("buvim", "buvijon", "бабушка").forEach { put(it, listOf("buvim", "buvijon", "бабушка")) }
            listOf("bobom", "bobojon", "дедушка").forEach { put(it, listOf("bobom", "bobojon", "дедушка")) }
        }
    }
}

@Singleton
class CallCommand @Inject constructor(
    private val contacts: ContactsHelper,
    private val launcher: IntentLauncher,
) : CommandModule {

    private fun dial(number: String, who: String): CommandResult {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)))
        return launcher.launch(intent, "$who ga qo'ng'iroq")
            .toResult("Telefon ilovasida $who ($number) raqami terildi. Qo'ng'iroq qilish uchun yashil tugmani bosing.")
    }

    override val functions = listOf(
        CommandFunction(
            name = "find_contact",
            description = "Kontaktlar orasidan ism bo'yicha qidiradi va telefon raqamlarini qaytaradi.",
            parameters = schema { string("name", "Kontakt nomi yoki qarindoshlik so'zi (onam, otam...)", required = true) },
            permissions = listOf(Manifest.permission.READ_CONTACTS),
            validate = { if (it.str("name") == null) "name bo'sh" else null },
            execute = { args ->
                val found = contacts.search(args.str("name")!!)
                if (found.isEmpty()) CommandResult.fail("\"${args.str("name")}\" nomli kontakt topilmadi.")
                else CommandResult.ok(
                    "${found.size} ta kontakt topildi.",
                    JsonArray(found.map { c -> buildJsonObject { put("name", c.name); put("number", c.number) } }),
                )
            },
        ),
        CommandFunction(
            name = "call_contact",
            description = "Kontaktga yoki raqamga qo'ng'iroq qilish uchun telefon ilovasini raqam terilgan holda ochadi. " +
                "Xavfsizlik uchun qo'ng'iroqni foydalanuvchi o'zi boshlaydi.",
            parameters = schema { string("name_or_number", "Kontakt nomi (onam, Ali) yoki telefon raqami", required = true) },
            validate = { if (it.str("name_or_number") == null) "name_or_number bo'sh" else null },
            execute = { args ->
                val target = args.str("name_or_number")!!
                if (ContactsHelper.looksLikeNumber(target)) {
                    dial(target.filter { it.isDigit() || it == '+' }, target)
                } else if (!contacts.hasPermission()) {
                    CommandResult.fail(Uz.Permissions.NEEDED.format(Uz.Permissions.CONTACTS))
                } else {
                    val found = contacts.search(target)
                    when {
                        found.isEmpty() -> CommandResult.fail("\"$target\" nomli kontakt topilmadi.")
                        found.size > 1 -> CommandResult.fail("Bir nechta mos kontakt topildi, qaysi biriga qo'ng'iroq qilishni aniqlashtiring.")
                            .copy(data = JsonArray(found.map { c -> buildJsonObject { put("name", c.name); put("number", c.number) } }))
                        else -> dial(found.first().number, found.first().name)
                    }
                }
            },
        ),
    )
}

@Singleton
class SmsCommand @Inject constructor(
    private val contacts: ContactsHelper,
    private val launcher: IntentLauncher,
) : CommandModule {

    override val functions = listOf(
        CommandFunction(
            name = "prepare_sms",
            description = "SMS xabarini tayyorlaydi va foydalanuvchi tasdiqlagach, xabarlar ilovasini matn yozilgan holda ochadi. " +
                "Xabarni foydalanuvchi o'zi yuboradi. Matnni foydalanuvchi aytgan ma'noda, tabiiy o'zbek tilida yozing.",
            parameters = schema {
                string("recipient", "Qabul qiluvchi: kontakt nomi yoki raqam", required = true)
                string("message", "Xabar matni", required = true)
            },
            validate = { args ->
                when {
                    args.str("recipient") == null -> "recipient bo'sh"
                    args.str("message") == null -> "message bo'sh"
                    args.str("message")!!.length > 1000 -> "xabar juda uzun"
                    else -> null
                }
            },
            confirmation = { args ->
                "${args.str("recipient")} uchun SMS tayyorlansinmi?\n\n\"${args.str("message")}\"\n\nXabarlar ilovasi ochiladi, yuborishni o'zingiz tasdiqlaysiz."
            },
            execute = { args ->
                val recipient = args.str("recipient")!!
                val message = args.str("message")!!
                val resolved: Pair<String, String>? = if (ContactsHelper.looksLikeNumber(recipient)) {
                    recipient to recipient.filter { it.isDigit() || it == '+' }
                } else if (contacts.hasPermission()) {
                    contacts.search(recipient).singleOrNull()?.let { it.name to it.number }
                } else null
                when {
                    resolved == null && !ContactsHelper.looksLikeNumber(recipient) && !contacts.hasPermission() ->
                        CommandResult.fail(Uz.Permissions.NEEDED.format(Uz.Permissions.CONTACTS))
                    resolved == null -> CommandResult.fail("\"$recipient\" kontakti topilmadi yoki bir nechta mos kontakt bor. Raqamni yoki to'liq ismni ayting.")
                    else -> {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(resolved.second)))
                            .putExtra("sms_body", message)
                        launcher.launch(intent, "SMS: ${resolved.first}")
                            .toResult("Xabarlar ilovasi ${resolved.first} uchun matn bilan ochildi. Yuborish tugmasini bosing.")
                    }
                }
            },
        ),
    )
}
