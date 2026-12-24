package launcher.models

import launcher.contracts.Offer
import launcher.contracts.Use

/** Models that were tried with the launcher. Nothing is downloaded until the person asks for it. */
val OFFERS = listOf(
    Offer("Moonshine tiny", SPEECH + "asr-models/sherpa-onnx-moonshine-tiny-en-int8.tar.bz2", "English only, quick", Use.HEAR, 107_600_538, "d5fe6ec4334fef36255b2a4010412cad4c007e33103fec62fb5d17cad88086f2"),
    Offer("Whisper base", SPEECH + "asr-models/sherpa-onnx-whisper-base.tar.bz2", "Many languages, slower", Use.HEAR, 207_557_382, "911b2083efd7c0dca2ac3b358b75222660dc09fb716d64fbfc417ba6c99ff3de"),
    Offer("Qwen3 1.7B", "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/d7f544eead698dbd1f15126ef60b45a1e1933222/Qwen3-1.7B-Q4_K_M.gguf", "Does what you ask on the phone, and answers simple questions", Use.CHAT, 1_107_409_472, "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897"),
    Offer("Supertonic 2", SPEECH + "tts-models/sherpa-onnx-supertonic-tts-int8-2026-03-06.tar.bz2", "A clear voice", Use.SPEAK, 84_692_981, "8c74359f63edd5045d47747f65331f0f6dbcbc91d7e898dd756d631295fe3259"),
)

private const val SPEECH = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
