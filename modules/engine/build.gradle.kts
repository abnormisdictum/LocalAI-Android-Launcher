plugins { id("com.android.library") }

val model = configurations.create("model")
val llama = configurations.create("llama")

dependencies {
    implementation("k2-fsa:sherpa-onnx:2.0.4@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    model("k2-fsa:silero_vad:asr-models@onnx")
    llama("ggml-org:llama.cpp:b13689@tar.gz")
}

/** Packs the small model that hears when someone speaks (Silero VAD) into the app. */
abstract class PackModel : DefaultTask() {
    @get:InputFiles abstract val model: ConfigurableFileCollection
    @get:OutputDirectory abstract val assets: DirectoryProperty

    @TaskAction fun pack() { model.singleFile.copyTo(assets.file("silero_vad.onnx").get().asFile, overwrite = true) }
}

val packModel = tasks.register<PackModel>("packModel") { model.from(configurations["model"]) }

androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(packModel, PackModel::assets) } }

/** The parts of the AI engine's source that the app needs. */
val llamaSource = layout.buildDirectory.dir("llama.cpp")
val unpackLlama = tasks.register<Sync>("unpackLlama") {
    from(provider { tarTree(resources.gzip(llama.singleFile)) }) {
        eachFile { relativePath = RelativePath(true, *relativePath.segments.drop(1).toTypedArray()) }
        listOf("CMakeLists.txt", "LICENSE", "cmake/**", "common/**", "ggml/**", "include/**", "src/**", "vendor/**").forEach { include("*/$it") }
        includeEmptyDirs = false
    }
    into(llamaSource)
}
tasks.matching { it.name.startsWith("configureCMake") || it.name.startsWith("buildCMake") }.configureEach { dependsOn(unpackLlama) }

android {
    ndkVersion = "29.0.14206865"
    buildFeatures { aidl = true }
    defaultConfig {
        ndk { abiFilters += "arm64-v8a" }
        // Always the fast build: an AI engine without optimisation is of no use, even for testing.
        externalNativeBuild { cmake { arguments += listOf("-DLLAMA_DIR=${llamaSource.get().asFile}", "-DCMAKE_BUILD_TYPE=Release", "-DANDROID_STL=c++_static"); targets += "thinker" } }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "4.1.2" } }
}
