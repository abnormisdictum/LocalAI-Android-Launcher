package launcher.engine;

/** Hears the text of an answer so far, as UTF-8. */
oneway interface IWords {
    void words(in byte[] text);
}
