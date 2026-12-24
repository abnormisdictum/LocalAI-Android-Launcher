package launcher.engine;

import launcher.engine.IWords;

/** An AI model in a process of its own. What it gets is the open file and the words, nothing else of the app. */
interface IThinker {
    /** Answers messages, as the request with this number, with the model in file, which is called name. All three texts are JSON as UTF-8. */
    byte[] answer(int request, String name, in ParcelFileDescriptor file, in byte[] messages, in byte[] tools, IWords listener);

    /** Ends that request, whatever is being done for it. */
    oneway void stop(int request);
}
