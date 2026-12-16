plugins {
   id("kotlin-conventions")
   id("kotest-jvm-conventions")
}

kotlin {
   sourceSets {
      jvmTest {
         dependencies {
            implementation(projects.kotestFramework.kotestFrameworkEngine)
            implementation(projects.kotestAssertions.kotestAssertionsCore)
            implementation(projects.kotestRunner.kotestRunnerJunit5)
         }
      }
   }
}

tasks.withType<Test>().configureEach {
   filter {
      // naming a @DoNotDiscover spec by its fully qualified name should run it
      includeTestsMatching("com.sksamuel.donotdiscover.HeavySpec")
   }
}
