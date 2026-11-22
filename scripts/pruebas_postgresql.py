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
ES_WINDOWS = os.name == "nt"
EXTENSION = ".exe" if ES_WINDOWS else ""
OPCIONES_PROCESO = {"creationflags": subprocess.CREATE_NO_WINDOW} if ES_WINDOWS else {}


def ejecutar(argumentos, registro, entorno=None, limite=60):
    resultado = subprocess.run(
        list(map(str, argumentos)), cwd=RAIZ, env=entorno, stdout=registro,
        stderr=subprocess.STDOUT, timeout=limite, **OPCIONES_PROCESO,
    )
    if resultado.returncode:
        raise RuntimeError(f"Falló {Path(argumentos[0]).name}; consultar el registro local.")


def verificar_versiones(binarios, ruta_jdk):
    versiones = {}
    for nombre, argumentos, patron in (
        ("jdk", [ruta_jdk / "bin" / f"javac{EXTENSION}", "-version"], r"\bjavac (21(?:[.+-]\S+)?)(?:\s|$)"),
        ("postgresql", [binarios / f"postgres{EXTENSION}", "--version"], r"PostgreSQL\) (18(?:[.][0-9]+)*)(?:\s|$)"),
    ):
        resultado = subprocess.run(
            list(map(str, argumentos)), capture_output=True, text=True, errors="replace",
            timeout=10, **OPCIONES_PROCESO,
        )
        coincidencia = re.search(patron, resultado.stdout + resultado.stderr)
        if resultado.returncode or not coincidencia:
            raise RuntimeError(f"Se requiere {'JDK 21' if nombre == 'jdk' else 'PostgreSQL 18'} en las rutas indicadas.")
        versiones[nombre] = coincidencia[1]
    return versiones


def detectar_jdk():
    if ES_WINDOWS:
        comando = (
            "$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; "
            "$selector = Join-Path ([IO.Directory]::GetCurrentDirectory()) '.mvn/seleccionar-jdk.ps1'; "
            "& ([ScriptBlock]::Create((Get-Content -LiteralPath $selector -Raw -Encoding UTF8)))"
        )
        resultado = subprocess.run(
            ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", comando],
            cwd=RAIZ, capture_output=True, encoding="utf-8", timeout=15, **OPCIONES_PROCESO,
        )
        ruta = resultado.stdout.strip()
        if resultado.returncode == 0 and ruta:
            return Path(ruta)
        return None

    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        return Path(java_home)
    javac = shutil.which("javac")
    return Path(javac).resolve().parent.parent if javac else None


def principal():
    opciones = argparse.ArgumentParser(description=__doc__)
    opciones.add_argument("--binarios", type=Path, help="Directorio bin de PostgreSQL 18")
    opciones.add_argument("--jdk", type=Path, help="Directorio de JDK 21, si difiere de JAVA_HOME")
    argumentos = opciones.parse_args()
    postgres = shutil.which("postgres")
    binarios = argumentos.binarios or (Path(postgres).resolve().parent if postgres else None)
    if binarios is None:
        opciones.error("Indica --binarios con el directorio bin de PostgreSQL 18.")
    binarios = binarios.resolve()
    ruta_jdk = argumentos.jdk or detectar_jdk()
    if ruta_jdk is None:
        opciones.error("Configura JAVA_HOME o indica --jdk con el directorio de JDK 21.")
    ruta_jdk = ruta_jdk.resolve()
    herramientas = {
        nombre: binarios / f"{nombre}{EXTENSION}"
        for nombre in ("initdb", "pg_ctl", "createdb", "postgres", "psql")
    }
    for ruta in (*herramientas.values(), ruta_jdk / "bin" / f"javac{EXTENSION}"):
        if not ruta.is_file():
            opciones.error(f"No se encontró el ejecutable {ruta}.")
    versiones = verificar_versiones(binarios, ruta_jdk)
    directorio = (RAIZ / "target" / ("postgresql-pruebas-" + uuid.uuid4().hex[:12])).resolve()
    if directorio.parent != RAIZ / "target":
        raise RuntimeError("El directorio temporal debe estar dentro de target.")
    directorio.mkdir(parents=True)
    datos = directorio / "datos"
    with socket.socket() as conexion:
        conexion.bind(("127.0.0.1", 0))
        puerto = conexion.getsockname()[1]
    entorno = {variable: valor for variable, valor in os.environ.items() if not variable.startswith("SPRING_")}
    for variable in ("PGPASSWORD", "PGHOST", "PGPORT", "PGDATABASE", "PGUSER", "PGSERVICE", "PGOPTIONS"):
        entorno.pop(variable, None)
    entorno.update({
        "JAVA_HOME": str(ruta_jdk), "MYHOME_PRUEBAS_URL": f"jdbc:postgresql://127.0.0.1:{puerto}/myhome_pruebas",
        "MYHOME_LEGADO_URL": f"jdbc:postgresql://127.0.0.1:{puerto}/myhome_legado_pruebas",
    })
    iniciado = False
    detenido = False
    with (directorio / "verificacion.log").open("w", encoding="utf-8") as registro:
        try:
            ejecutar([herramientas["initdb"], "-D", datos, "-U", "auditor_pruebas", "-A", "trust",
                      "--encoding=UTF8", "--locale=C"], registro, entorno)
            # La autenticación trust solo pertenece al clúster ficticio y al puerto temporal.
            ejecutar([herramientas["pg_ctl"], "-D", datos, "-l", directorio / "servidor.log", "-o",
                      f"-h 127.0.0.1 -p {puerto} -c max_connections=40 -c unix_socket_directories=",
                      "-w", "-t", "30", "start"], registro, entorno)
            iniciado = True
            for nombre in ("myhome_pruebas", "myhome_legado_pruebas", "myhome_conflicto_pruebas",
                           "myhome_mantenimiento_pruebas", "myhome_arranque_pruebas", "myhome_notificaciones_pruebas",
                           "myhome_demostracion_pruebas", "myhome_seguridad_pruebas"):
                ejecutar([herramientas["createdb"], "-h", "127.0.0.1", "-p", puerto,
                          "-U", "auditor_pruebas", nombre], registro, entorno)
            preparar_esquema_privado(herramientas["psql"], puerto, registro, entorno)
            maven = [RAIZ / "mvnw.cmd"] if ES_WINDOWS else ["sh", RAIZ / "mvnw"]
            compilacion = directorio / "compilacion"
            # El IDE puede recompilar target/classes mientras cambia el contrato de un formulario.
            ejecutar([*maven, "-B", f"-Dmyhome.directorio.compilacion={compilacion}",
                      f"-Dsurefire.reportNameSuffix={directorio.name}", "test"],
                     registro, entorno, limite=600)
        finally:
            if iniciado or (datos / "postmaster.pid").is_file():
                resultado = subprocess.run(
                    [str(herramientas["pg_ctl"]), "-D", str(datos), "-m", "fast", "-w", "-t", "30", "stop"],
                    cwd=RAIZ, env=entorno, stdout=registro, stderr=subprocess.STDOUT,
                    timeout=40, **OPCIONES_PROCESO,
                )
                detenido = resultado.returncode == 0
            resultados = []
            for informe in sorted((directorio / "compilacion/surefire-reports").glob(f"TEST-*-{directorio.name}.xml")):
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


def preparar_esquema_privado(psql, puerto, registro, entorno):
    conexion = [psql, "-X", "-w", "-v", "ON_ERROR_STOP=1", "-h", "127.0.0.1", "-p", puerto,
                "-d", "myhome_seguridad_pruebas"]
    ejecutar([*conexion, "-U", "auditor_pruebas", "-c", """
        CREATE ROLE administrador_db_pruebas LOGIN CREATEROLE;
        ALTER DATABASE myhome_seguridad_pruebas OWNER TO administrador_db_pruebas;
        CREATE ROLE anon;
        CREATE ROLE authenticated;
        CREATE ROLE service_role BYPASSRLS;
    """], registro, entorno)
    ejecutar([*conexion, "-U", "administrador_db_pruebas", "-f", RAIZ / "db/supabase/preparar_acceso.sql"],
             registro, entorno)


if __name__ == "__main__":
    try:
        principal()
    except (OSError, RuntimeError, subprocess.TimeoutExpired) as excepcion:
        raise SystemExit(str(excepcion)) from excepcion
