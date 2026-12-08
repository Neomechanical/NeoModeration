package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.file.Path;

/** One file format another chat filter keeps its lists in. */
interface FilterParser {
    /** Reads what this format finds in the filter's folder; an empty result when it has no such files. */
    ImportedLists parse(Path folder) throws IOException;
}
