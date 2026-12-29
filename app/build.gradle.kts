plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.wdaniel1993.inkduo"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.wdaniel1993.inkduo"
        minSdk = 29
        targetSdk = 35
        versionCode = providers.gradleProperty("versionCode").orElse("1").get().toInt()
        versionName = providers.gradleProperty("versionName").orElse("0.1.0").get()
    }

    val keystoreFile = providers.environmentVariable("INKDUO_KEYSTORE_FILE").orNull
    signingConfigs {
        // The one keystore in the repo, and test-only: it signs debug builds so every test build
        // has the same signature and installs next to the real app. Never use it for a release.
        create("test") {
            storeType = "PKCS12"
            storeFile = rootProject.file("keystore/inkduo-test.p12")
            storePassword = "inkduo-test"
            keyAlias = "inkduo-test"
            keyPassword = "inkduo-test"
        }
        if (keystoreFile != null) {
            create("release") {
                storeType = "PKCS12"
                storeFile = file(keystoreFile)
                storePassword = providers.environmentVariable("INKDUO_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("INKDUO_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("INKDUO_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to the real app: id .test, name "Inkduo Test" (app/src/debug/res).
            applicationIdSuffix = ".test"
            signingConfig = signingConfigs.getByName("test")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        // Robolectric needs the merged resources to open real Activities on the JVM.
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "1500m" }
        }
    }
    packaging {
        // onyxsdk-pen and onyxsdk-pennative both ship this library; either copy is fine.
        jniLibs.pickFirsts.add("lib/*/libc++_shared.so")
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

// The Android SDK jar Robolectric runs against is a normal Gradle dependency, so its checksum is
// verified like every other artifact; the tests run offline against the copy in build/.
val robolectricSdk: Configuration by configurations.creating
val robolectricSdkDir = layout.buildDirectory.dir("robolectric-sdk")
val copyRobolectricSdk = tasks.register<Copy>("copyRobolectricSdk") {
    from(robolectricSdk)
    into(robolectricSdkDir)
}
tasks.withType<Test>().configureEach {
    dependsOn(copyRobolectricSdk)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricSdkDir.get().asFile.absolutePath)
}

afterEvaluate {
    val unit = tasks.named<Test>("testDebugUnitTest").get()
    // Heavy bridge proofs (exhaustive walks and seeded searches) are not part of normal tests.
    unit.filter { excludeTestsMatching("*BridgeProofTest*") }
    tasks.register<Test>("bridgeProofs") {
        group = "verification"
        description = "Heavy bridge proofs: exhaustive walks and seeded searches (not in normal tests)"
        dependsOn(unit.taskDependencies.getDependencies(unit))
        testClassesDirs = unit.testClassesDirs
        classpath = unit.classpath
        useJUnit()
        filter { includeTestsMatching("*BridgeProofTest*") }
        maxHeapSize = "1500m"
        systemProperty("robolectric.offline", "true")
        systemProperty("robolectric.dependency.dir", robolectricSdkDir.get().asFile.absolutePath)
        reports {
            html.outputLocation.set(layout.buildDirectory.dir("reports/tests/bridgeProofs"))
            junitXml.outputLocation.set(layout.buildDirectory.dir("test-results/bridgeProofs"))
        }
    }
}

dependencies {
    // Onyx Pen SDK, pinned as the spec requires (verified on the Note Air6 C by SadPaint, MIT).
    implementation("com.onyx.android.sdk:onyxsdk-pen:1.5.4.4") {
        // Unused legacy helpers that are no longer on Maven Central.
        exclude(group = "pub.devrel", module = "easypermissions")
        exclude(group = "com.tencent", module = "mmkv")
        exclude(group = "com.jakewharton.hugo.fix", module = "hugo-annotations")
    }
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
    testImplementation("junit:junit:4.13.2")
    // JVM smoke tests: open every Activity on Robolectric and draw a frame.
    testImplementation("org.robolectric:robolectric:4.15.1")
    robolectricSdk("org.robolectric:android-all-instrumented:10-robolectric-5803371-i7")
}

