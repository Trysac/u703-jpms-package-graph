# Security

This tool reads compiled class files and module descriptors. It does not execute any code from the analysed artifacts. Inputs are limited to the supplied path; no network access is performed.

## Defended

- Class files and `module-info.class` are parsed with ASM; the analysed classes are never loaded or executed.
- Directory input is walked under the supplied directory; JAR input is read with `ZipFile` and archive entries are read in memory. Archive entry names are not used as filesystem paths, so the tool does not extract archives to disk.
- Malformed, unreadable or unparsable input is rejected with `IllegalArgumentException`; the CLI catches it, writes an error to stderr and returns exit code `2`.
- Error messages contain the input path or failing file name from the supplied input. The tool has no credentials, secrets or network configuration.

## Not defended

- No resource limits: each class file and JAR entry is read fully into memory with `readAllBytes`; there is no file-size, entry-count, cycle-count or timeout limit.
- No sandbox against CPU or memory exhaustion from large inputs or adversarial bytecode. ASM is used for parsing, but the tool adds no separate limits.
- `unusedExports()` and `cycles()` can produce large results; cycle enumeration is exponential in the worst case.
- No authentication, authorization or input trust boundary: the caller chooses the path and is assumed to be the operator.
- JAR files are not verified cryptographically or checked for zip-bomb structure.
- Output rendering is outside the tool; DOT, Mermaid, JSON and text output are passed to stdout and may be rendered by other tools.

Report security issues privately to the maintainers.
