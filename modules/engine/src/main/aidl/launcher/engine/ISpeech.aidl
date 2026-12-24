package launcher.engine;

import android.os.SharedMemory;

/** Speech recognition and voices in a process of their own. The folder holds the model; sound crosses in shared memory. */
interface ISpeech {
    /** The text in sound, and in language[0] its language when that is known. */
    String hear(String folder, in SharedMemory sound, int rate, out String[] language);

    /** The sound of text; rate[0] is its samples a second. */
    SharedMemory speak(String folder, String text, out int[] rate);
}
