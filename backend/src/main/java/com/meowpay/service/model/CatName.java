package com.meowpay.service.model;

import com.meowpay.exception.ErrorCode;
import com.meowpay.exception.MeowPayException;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * A cat's display name, normalized before it is validated, so what we check is exactly what we
 * store. NFKC folds compatibility look-alikes (full-width "Ｌｕｎａ" becomes "Luna"); the
 * allowlist then rejects control, format and zero-width characters that could make an empty,
 * invisible or impersonating name.
 */
public record CatName(String value) {

    /** Matches cats.name VARCHAR(50); checked after normalization, which can lengthen text. */
    public static final int MAX_LENGTH = 50;
    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");
    private static final Pattern ALLOWED = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} '.\\-]*");

    public static CatName of(String raw) {
        String normalized = WHITESPACE_RUN.matcher(Normalizer.normalize(raw, Normalizer.Form.NFKC).strip())
                .replaceAll(" ");
        if (normalized.isEmpty() || normalized.length() > MAX_LENGTH || !ALLOWED.matcher(normalized).matches()) {
            throw new MeowPayException(ErrorCode.INVALID_CAT_NAME,
                    "Names are 1-" + MAX_LENGTH + " characters: letters, numbers, spaces, ' - and .,"
                            + " starting with a letter or number");
        }
        return new CatName(normalized);
    }
}
