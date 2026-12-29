plugins { id("com.android.application") }

android {
    namespace = "example.demo"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugarJdkLibs)
    implementation(project(":core:shared"))
    (1..8).forEach { implementation(project(":feature$it:api")) }
}
