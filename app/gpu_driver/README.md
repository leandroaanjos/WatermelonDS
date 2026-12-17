# Bundled GPU driver

Place a compatible arm64 Turnip driver package (`.zip`) in this directory, or
pass `-PgpuDriver=<path-to-package.zip>` to Gradle. The package must contain
`meta.json` and the library named by its `libraryName` field.

The binary package is intentionally ignored and is not committed to the source
repository.
