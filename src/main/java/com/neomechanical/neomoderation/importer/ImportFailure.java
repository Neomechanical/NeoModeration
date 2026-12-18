package com.neomechanical.neomoderation.importer;

import java.io.IOException;

/** A file the import needed but could not read: which file and why, with no English text. */
public final class ImportFailure extends IOException {
    /** Why a file could not be read. */
    public enum Kind {
        TOO_LARGE("import.too-large"), NOT_YAML("import.not-yaml"), UNREADABLE("import.unreadable");

        private final String messageKey;

        Kind(String messageKey) {
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    private final transient Kind kind;
    private final String file;

    public ImportFailure(Kind kind, String file, Throwable cause) {
        super(kind + ": " + file, cause);
        this.kind = kind;
        this.file = file;
    }

    public Kind kind() {
        return kind;
    }

    public String file() {
        return file;
    }
}
