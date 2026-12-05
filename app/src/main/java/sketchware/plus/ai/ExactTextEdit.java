package sketchware.plus.ai;

/** Literal edits against the text returned by a read tool. */
final class ExactTextEdit {
    static int locate(String current, String find) {
        if (find == null || find.isEmpty()) throw new IllegalArgumentException("Supply a nonempty find snippet.");
        int start = current.indexOf(find);
        if (start < 0) throw new IllegalArgumentException("Snippet has changed or is missing. Read the current text again.");
        if (current.indexOf(find, start + 1) >= 0) {
            throw new IllegalArgumentException("Snippet occurs more than once. Include surrounding text.");
        }
        return start;
    }

    static String replace(String current, String find, String replacement) {
        int start = locate(current, find);
        return current.substring(0, start) + replacement + current.substring(start + find.length());
    }
}
