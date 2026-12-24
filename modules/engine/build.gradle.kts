plugins { id("com.android.library") }

val model = configurations.create("model")

dependencies {
    implementation("k2-fsa:sherpa-onnx:2.0.4@aar")
    model("k2-fsa:silero_vad:asr-models@onnx")
}

/** Packs the small model that hears when someone speaks (Silero VAD) into the app. */
abstract class PackModel : DefaultTask() {
    @get:InputFiles abstract val model: ConfigurableFileCollection
    @get:OutputDirectory abstract val assets: DirectoryProperty

    @TaskAction fun pack() { model.singleFile.copyTo(assets.file("silero_vad.onnx").get().asFile, overwrite = true) }
}

val packModel = tasks.register<PackModel>("packModel") { model.from(configurations["model"]) }

androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(packModel, PackModel::assets) } }
