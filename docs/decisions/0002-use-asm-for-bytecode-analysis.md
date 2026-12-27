# Use ASM for bytecode analysis

Status: accepted (generated, pending human review)

## Context

The tool needs to read compiled class files and module descriptors to build dependency graphs.

## Decision

Use the ASM library (org.ow2.asm:asm) for parsing class files and module-info.class, as it is a mature, lightweight bytecode manipulation framework supporting all relevant JVM features.

## Consequences

Dependency on ASM (version 9.8). The standard library provides no equivalent; using ASM avoids writing a custom class file parser.
