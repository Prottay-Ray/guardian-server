package io.github.prottayray.guardian.server.validator;

import java.util.regex.Pattern;

// CEL only says that it found no overload, which nobody understands who has not read its specification.
final class TypeMixHint {

    private static final String NUMBER = "(int|uint|double)";
    private static final Pattern TEXT_AND_NUMBER = Pattern.compile(
            "no matching overload for '_.{1,2}_' applied to '\\((string, " + NUMBER + "|" + NUMBER + ", string)\\)'");

    private TypeMixHint() {}

    static String of(String message) {
        return TEXT_AND_NUMBER.matcher(message).find()
                ? "\nA text and a number cannot be compared or joined. Write string(…) around the number, such as "
                        + "string(context.tripId)"
                : "";
    }
}
