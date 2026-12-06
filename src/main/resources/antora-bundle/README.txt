Place the following two offline files in this folder before running `mvn clean package`:
  1. antora-runtime.zip  (contains package.json and node_modules/ for @antora/cli + @antora/site-generator)
  2. ui-bundle.zip       (Antora default UI bundle)

You can generate both automatically by running:
  Windows: scripts\prepare-offline-bundle.bat
  Linux:   ./scripts/prepare-offline-bundle.sh
