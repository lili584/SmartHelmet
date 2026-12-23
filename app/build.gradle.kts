plugins { id("com.android.application") version "9.2.1" }
android {
    namespace = "cn.ride.helmet"
    compileSdk = 36
    defaultConfig {
        minSdk = 31
        targetSdk = 36
        versionCode = 5
        versionName = "0.4.1"
    }
}
dependencies { implementation("androidx.core:core:1.10.1") { isTransitive=false }; testImplementation("junit:junit:4.13.2") }
