plugins {
   id("kotest-jvm-conventions")
   id("kotest-js-conventions")
   id("kotest-wasi-conventions")
   id("kotest-android-native-conventions")
   id("kotest-watchos-device-conventions")
   id("kotest-native-conventions")
   id("kotest-publishing-conventions")
   id("com.google.devtools.ksp").version("2.3.9")
   id("io.kotest").version("6.1.11")
}

kotlin {
   sourceSets {

      commonMain {
         dependencies {
            implementation(libs.kotlin.reflect)
            api(projects.kotestCommon)
            api(projects.kotestAssertions.kotestAssertionsShared)
            api(projects.kotestProperty)
            implementation(libs.kotlinx.coroutines.core)
            implementation(projects.kotestFramework.kotestFrameworkEngine)
         }
      }

      jvmTest {
         dependencies {
            implementation(projects.kotestFramework.kotestFrameworkEngine)
            implementation(projects.kotestAssertions.kotestAssertionsCore)
         }
      }
   }
}
