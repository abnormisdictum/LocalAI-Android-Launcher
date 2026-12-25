import com.android.build.api.dsl.LibraryExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.library") version "9.5.3" apply false
    id("com.android.lint") version "9.5.3" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// What every module shares, so that a module's own build file only says what is special about it.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        pluginManager.apply("com.android.lint") // without it, lint passes over these modules
        dependencies {
            // Android has org.json built in; these modules only need it to compile and to be tested.
            "compileOnly"("org.json:json:20261213")
            "testImplementation"("org.json:json:20261213")
        }
    }
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            namespace = "launcher.${project.name}"
            compileSdk { version = release(37) { minorApiLevel = 2 } }
            defaultConfig { minSdk = 29 }
            testOptions { unitTests.isIncludeAndroidResources = true }
        }
        dependencies { "testImplementation"("org.robolectric:robolectric:4.18.1") }
    }
    if (path.startsWith(":modules:")) afterEvaluate {
        dependencies {
            "implementation"(project(":contracts"))
            "testImplementation"("junit:junit:4.13.2")
            "testImplementation"("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
    afterEvaluate { extensions.findByType<KotlinBaseExtension>()?.jvmToolchain(21) }
    // The tests steer time with a part of coroutines that is still marked as experimental.
    tasks.withType<KotlinCompilationTask<*>>().matching { "UnitTest" in it.name || it.name == "compileTestKotlin" }.configureEach { compilerOptions.optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi") }
}

/** Fails the build when the code breaks one of the project's rules that a machine can check. */
val checkRules = tasks.register("checkRules") {
    val modules = fileTree("modules") { include("*/src/main/**/*.kt", "*/build.gradle.kts"); exclude("**/build/**") }
    val app = fileTree("app/src/main") { include("**/*.kt") }
    val contracts = fileTree("contracts/src/main") { include("**/*.kt") }
    val root = rootDir
    inputs.files(modules, app, contracts)
    doLast {
        val network = Regex("""java\.net\.(?!URI\b|URLEncoder\b)|javax\.net|openConnection|openStream\(|android\.net\.(http|wifi|Network)|android\.webkit|okhttp|io\.ktor|DownloadManager|java\.nio\.channels\.\w*Socket""")
        val wrong = (modules + app + contracts).flatMap { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            val text = file.readText()
            listOfNotNull(
                "$path opens a connection: only modules/connection may.".takeIf { network.containsMatchIn(text) && !path.startsWith("modules/connection/") },
                "$path uses another module: modules may only use contracts.".takeIf { path.endsWith("build.gradle.kts") && "project(" in text },
            )
        }
        check(wrong.isEmpty()) { wrong.joinToString("\n") }
    }
}
subprojects { tasks.matching { it.name == "check" || it.name == "preBuild" }.configureEach { dependsOn(checkRules) } }
