#!/usr/bin/env bash
# Compila los scripts del juego (contra stubs de Unity) y ejecuta las pruebas puras.
set -e
cd "$(dirname "$0")/../.."
mkdir -p tools/build
SCRIPTS=$(find Assets/Scripts -name '*.cs')
echo "== Compilando scripts del juego (con stubs de UnityEngine)"
mcs -target:library -out:tools/build/RitmoJat.dll -nowarn:1591 \
    tools/stubs/UnityStubs.cs $SCRIPTS
echo "== Compilando pruebas (con stub de NUnit)"
mcs -target:exe -out:tools/build/pruebas.exe -r:tools/build/RitmoJat.dll \
    tools/stubs/NUnitStubs.cs tools/pruebas/Ejecutar.cs \
    Assets/Tests/EditMode/ChartParserTests.cs Assets/Tests/EditMode/JudgeTests.cs
echo "== Ejecutando"
mono tools/build/pruebas.exe
