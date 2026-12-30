import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

/**
 * The example files in docs/api are the golden files of the API contract (see docs/architecture.md, section 3).
 * They are embedded into a generated commonTest source, ContractFixtures.kt, so the tests read the files
 * themselves on Android and iOS alike: there is no copy to keep in sync.
 */
val generateContractFixtures by tasks.registering {
    val inputDir = rootProject.layout.projectDirectory.dir("docs/api")
    val outputDir = layout.buildDirectory.dir("generated/contractFixtures/kotlin")
    inputs.dir(inputDir).withPropertyName("contracts")
    outputs.dir(outputDir).withPropertyName("fixtures")
    doLast {
        fun literal(s: String) = buildString {
            append('"')
            for (c in s.replace("\r\n", "\n")) when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '$' -> append("\\$")
                '\n' -> append("\\n")
                else -> append(c)
            }
            append('"')
        }
        val files = inputDir.asFile.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }
        val entries = files.joinToString("\n") { f -> "        ${literal(f.name)} to ${literal(f.readText())}," }
        val out = outputDir.get().file("com/crazyapps/mikhuy/contract/ContractFixtures.kt").asFile
        out.parentFile.mkdirs()
        out.writeText(
            "// Generated from docs/api by :shared:generateContractFixtures. Do not edit.\n" +
                "package com.crazyapps.mikhuy.contract\n\n" +
                "object ContractFixtures {\n" +
                "    /** File name in docs/api to its content. */\n" +
                "    val files: Map<String, String> = mapOf(\n" +
                entries + "\n" +
                "    )\n" +
                "}\n",
        )
    }
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    android {
       namespace = "com.crazyapps.mikhuy.shared"
       compileSdk = libs.versions.android.compileSdk.get().toInt()
       minSdk = libs.versions.android.minSdk.get().toInt()
       compilerOptions {
           jvmTarget = JvmTarget.JVM_11
       }
       androidResources {
           enable = true
       }
       withHostTest {
           isIncludeAndroidResources = true
       }
       withDeviceTestBuilder {
           sourceSetTreeName = "test"
       }.configure {
           instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
       }
    }
    sourceSets {
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.core.ktx)
            // The in-app camera, and asking for its permission.
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.androidx.activity.compose)
            // Sign in with Google; the Play services part backs it below Android 14.
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.playServices)
            implementation(libs.googleid)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.navigationevent.compose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.io.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.auth)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.kotlinxJson)
            api(libs.multiplatformSettings)
        }
        commonTest {
            // docs/api example files, embedded as Kotlin strings so the contract tests run on every target.
            kotlin.srcDir(generateContractFixtures)
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.ktor.client.mock)
                implementation(libs.multiplatformSettings.test)
            }
        }
        // Compose UI tests on the JVM.
        getByName("androidHostTest").dependencies {
            implementation(libs.compose.uiTest)
            implementation(libs.robolectric)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}
compose.resources {
    packageOfResClass = "com.crazyapps.mikhuy.resources"
    publicResClass = false
}
