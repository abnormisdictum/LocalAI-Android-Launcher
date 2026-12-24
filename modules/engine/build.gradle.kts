plugins { id("com.android.library") }

val model = configurations.create("model")
val wake = configurations.create("wake")
val llama = configurations.create("llama")

dependencies {
    implementation("k2-fsa:sherpa-onnx:2.0.4@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    model("k2-fsa:silero_vad:asr-models@onnx")
    wake("k2-fsa:sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20:kws-models@tar.bz2")
    llama("ggml-org:llama.cpp:b13689@tar.gz")
}

/** Packs two small models into the app: one hears when someone speaks (Silero VAD), the other hears the wake word. */
abstract class PackModels : DefaultTask() {
    @get:InputFiles abstract val speech: ConfigurableFileCollection
    @get:InputFiles abstract val wake: ConfigurableFileCollection
    @get:OutputDirectory abstract val assets: DirectoryProperty
    @get:Inject abstract val archives: ArchiveOperations
    @get:Inject abstract val files: FileSystemOperations

    @TaskAction fun pack() {
        files.sync {
            into(assets)
            from(speech) { rename { "silero_vad.onnx" } }
            from(archives.tarTree(archives.bzip2(wake.singleFile))) {
                include("*/encoder*chunk-16*.int8.onnx", "*/decoder*chunk-16*.onnx", "*/joiner*chunk-16*.int8.onnx", "*/tokens.txt", "*/en.phone")
                eachFile { path = "wake/" + if (name.endsWith(".onnx")) name.substringBefore('-') + ".onnx" else name }
                includeEmptyDirs = false
            }
        }
        // The engine wants a list of words at the start, before the person's own.
        assets.file("wake/none.txt").get().asFile.writeText("Z ZH Z ZH Z ZH\n")
    }
}

val packModels = tasks.register<PackModels>("packModels") {
    speech.from(configurations["model"])
    wake.from(configurations["wake"])
}

androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(packModels, PackModels::assets) } }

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
