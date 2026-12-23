plugins { id("com.android.application") version "9.2.1" }
android {
    namespace = "cn.ride.helmet"
    compileSdk = 36
    defaultConfig {
        minSdk = 31
        testInstrumentationRunner = "cn.ride.helmet.ScrollSmoke"
        targetSdk = 36
        versionCode = 6
        versionName = "0.4.2"
    }
}
dependencies { implementation("androidx.core:core:1.10.1") { isTransitive=false }; testImplementation("junit:junit:4.13.2") }
