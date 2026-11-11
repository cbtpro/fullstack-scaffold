# Repository guidance

- Prefer the existing stack and standard tools. Add a dependency only when existing tools cannot reasonably meet a concrete requirement; document why it is needed and what developers must install or maintain.
- Keep repository automation in Bash or PowerShell. Do not require Python or another scripting runtime for project initialization, publishing, or verification.
- Keep shared features optional and reusable. New projects should only receive the modules they select.
- Use established practices with clear tradeoffs: safe defaults, explicit configuration, replaceable implementations, stable contracts, and meaningful failure-path tests. Document platform limitations instead of hiding them behind a silent fallback.
