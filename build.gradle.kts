plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}

// APK fayllarini release/ papkasiga nusxalash:  ./gradlew copyApks
tasks.register<Copy>("copyApks") {
    description = "Yig'ilgan APK fayllarini release/ papkasiga nusxalaydi"
    from("app/build/outputs/apk/debug") {
        include("*.apk")
        rename { "ELDOR-AI-debug.apk" }
    }
    from("app/build/outputs/apk/release") {
        include("*.apk")
        exclude("*unsigned*")
        rename { "ELDOR-AI-release.apk" }
    }
    into(layout.projectDirectory.dir("release"))
    mustRunAfter(":app:assembleDebug", ":app:assembleRelease")
}
