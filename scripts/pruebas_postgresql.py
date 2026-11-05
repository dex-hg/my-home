"""Ejecuta las pruebas en un clúster PostgreSQL temporal dentro de target.

No acepta una conexión de producción, no usa su contraseña ni borra directorios.
El servidor escucha únicamente en 127.0.0.1 y se detiene en un bloque finally.
"""

import argparse
from datetime import datetime, timezone
import json
import os
import re
from pathlib import Path
import shutil
import socket
import subprocess
import uuid
import xml.etree.ElementTree as xml


RAIZ = Path(__file__).resolve().parents[1]


def ejecutar(argumentos, registro, entorno=None, limite=60):
    resultado = subprocess.run(
        list(map(str, argumentos)), cwd=RAIZ, env=entorno, stdout=registro,
        stderr=subprocess.STDOUT, timeout=limite, creationflags=subprocess.CREATE_NO_WINDOW,
    )
    if resultado.returncode:
        raise RuntimeError(f"Falló {Path(argumentos[0]).name}; consultar el registro local.")


def verificar_versiones(binarios, ruta_jdk):
    versiones = {}
    for nombre, argumentos, patron in (
        ("jdk", [ruta_jdk / "bin/java.exe", "-version"], r'version "(21(?:[.][0-9]+)*(?:[^0-9][^\"]*)?)"'),
        ("postgresql", [binarios / "postgres.exe", "--version"], r"PostgreSQL\) (18(?:[.][0-9]+)*)(?:\s|$)"),
    ):
        resultado = subprocess.run(
            list(map(str, argumentos)), capture_output=True, text=True, errors="replace",
            timeout=10, creationflags=subprocess.CREATE_NO_WINDOW,
        )
        coincidencia = re.search(patron, resultado.stdout + resultado.stderr)
        if resultado.returncode or not coincidencia:
            raise RuntimeError(f"Se requiere {'JDK 21' if nombre == 'jdk' else 'PostgreSQL 18'} en las rutas indicadas.")
        versiones[nombre] = coincidencia[1]
    return versiones


def principal():
    opciones = argparse.ArgumentParser(description=__doc__)
    opciones.add_argument("--binarios", type=Path, required=True, help="Directorio bin de PostgreSQL")
    opciones.add_argument("--jdk", type=Path, required=True)
    argumentos = opciones.parse_args()
    binarios = argumentos.binarios.resolve()
    ruta_jdk = argumentos.jdk.resolve()
    ruta_maven = shutil.which("mvn.cmd")
    if not ruta_maven or not (ruta_jdk / "bin/java.exe").is_file():
        raise RuntimeError("Se requieren Maven y un JDK local.")
    for herramienta in ("initdb.exe", "pg_ctl.exe", "createdb.exe", "postgres.exe"):
        if not (binarios / herramienta).is_file():
            raise RuntimeError(f"Falta {herramienta} en el directorio indicado.")
    versiones = verificar_versiones(binarios, ruta_jdk)
    directorio = (RAIZ / "target" / ("postgresql-pruebas-" + uuid.uuid4().hex[:12])).resolve()
    if not directorio.is_relative_to((RAIZ / "target").resolve()):
        raise RuntimeError("El directorio temporal debe estar dentro de target.")
    directorio.mkdir(parents=True)
    datos = directorio / "datos"
    with socket.socket() as conexion:
        conexion.bind(("127.0.0.1", 0))
        puerto = conexion.getsockname()[1]
    entorno = os.environ.copy()
    for variable in ("PGPASSWORD", "PGHOST", "PGPORT", "PGDATABASE", "PGUSER", "PGSERVICE", "PGOPTIONS"):
        entorno.pop(variable, None)
    entorno.update({
        "JAVA_HOME": str(ruta_jdk), "MYHOME_PRUEBAS_URL": f"jdbc:postgresql://127.0.0.1:{puerto}/myhome_pruebas",
        "MYHOME_LEGADO_URL": f"jdbc:postgresql://127.0.0.1:{puerto}/myhome_legado_pruebas",
        "MYHOME_PRUEBAS_CONTROLADOR": "org.postgresql.Driver", "MYHOME_PRUEBAS_USUARIO": "auditor_pruebas",
        "MYHOME_PRUEBAS_DIALECTO": "org.hibernate.dialect.PostgreSQLDialect",
        "MYHOME_PRUEBAS_DDL": "validate", "MYHOME_PRUEBAS_MIGRAR": "true", "MYHOME_PRUEBAS_VERIFICAR": "true",
    })
    iniciado = False
    detenido = False
    with (directorio / "verificacion.log").open("w", encoding="utf-8") as registro:
        try:
            ejecutar([binarios / "initdb.exe", "-D", datos, "-U", "auditor_pruebas", "-A", "trust",
                      "--encoding=UTF8", "--locale=C"], registro, entorno)
            # La autenticación trust solo pertenece al clúster ficticio y al puerto temporal.
            ejecutar([binarios / "pg_ctl.exe", "-D", datos, "-l", directorio / "servidor.log",
                      "-o", f"-h 127.0.0.1 -p {puerto} -c max_connections=40", "-w", "-t", "30", "start"], registro, entorno)
            iniciado = True
            for nombre in ("myhome_pruebas", "myhome_legado_pruebas", "myhome_conflicto_pruebas",
                           "myhome_mantenimiento_pruebas", "myhome_arranque_pruebas"):
                ejecutar([binarios / "createdb.exe", "-h", "127.0.0.1", "-p", puerto,
                          "-U", "auditor_pruebas", nombre], registro, entorno)
            ejecutar([ruta_maven, "-o", "-B", "test"], registro, entorno, limite=180)
        finally:
            if iniciado or (datos / "postmaster.pid").is_file():
                resultado = subprocess.run(
                    [str(binarios / "pg_ctl.exe"), "-D", str(datos), "-m", "fast", "-w", "-t", "30", "stop"],
                    cwd=RAIZ, env=entorno, stdout=registro, stderr=subprocess.STDOUT,
                    timeout=40, creationflags=subprocess.CREATE_NO_WINDOW,
                )
                detenido = resultado.returncode == 0
            resultados = []
            for informe in sorted((RAIZ / "target/surefire-reports").glob("TEST-*.xml")):
                suite = xml.parse(informe).getroot()
                resultados.append({clave: suite.get(clave) for clave in ("name", "tests", "failures", "errors", "skipped")})
            resumen = {
                "fecha_utc": datetime.now(timezone.utc).isoformat(), "direccion": "127.0.0.1", "puerto_temporal": puerto,
                "directorio_temporal": str(directorio), "base_operativa_utilizada": False, "versiones": versiones,
                "servidor_temporal_detenido": detenido, "suites": resultados,
            }
            (directorio / "resultado.json").write_text(json.dumps(resumen, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            print(f"Evidencia: {directorio / 'resultado.json'}")
            print(f"Servidor temporal detenido: {detenido}")
    if iniciado and not detenido:
        raise RuntimeError("No se pudo confirmar la detención del servidor temporal.")
    print("Pruebas PostgreSQL completadas.")


if __name__ == "__main__":
    principal()
