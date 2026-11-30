const maximoBytesArchivo = 3 * 1024 * 1024;

function mostrarErrorArchivos(formulario, mensaje) {
    const aviso = formulario.querySelector('[data-error-archivos]');
    aviso.textContent = mensaje;
    aviso.hidden = !mensaje;
    if (mensaje) aviso.focus();
}

function prepararSustento(formulario) {
    const entrada = formulario.querySelector('[data-sustento]');
    const quitar = formulario.querySelector('[data-quitar-sustento]');
    if (!entrada || !quitar) return;
    entrada.addEventListener('change', () => {
        quitar.hidden = !entrada.files.length;
        mostrarErrorArchivos(formulario, '');
    });
    quitar.addEventListener('click', () => {
        entrada.value = '';
        quitar.hidden = true;
        mostrarErrorArchivos(formulario, '');
        entrada.focus();
    });
}

function prepararFotos(formulario) {
    if (typeof DataTransfer !== 'function') return;
    const entrada = formulario.querySelector('[data-fotos-nuevas]');
    if (!entrada) return;
    const maximoFotos = Number(entrada.dataset.maximoFotos);
    const lista = formulario.querySelector('[data-previsualizacion]');
    const estado = formulario.querySelector('[data-estado-fotos]');
    const guardadas = Array.from(formulario.querySelectorAll('[data-foto-guardada]'));
    const vistas = new Map();
    let elegidas = [];
    let portadaNueva = null;

    function conservar(archivo, indice) {
        if (!vistas.has(archivo)) vistas.set(archivo, URL.createObjectURL(archivo));
        const fila = document.createElement('li');
        fila.className = 'foto-edicion';
        const imagen = document.createElement('img');
        imagen.src = vistas.get(archivo);
        imagen.alt = '';
        const datos = document.createElement('div');
        datos.className = 'foto-edicion-datos';
        const nombre = document.createElement('p');
        nombre.className = 'text-break mb-1';
        nombre.textContent = archivo.name;
        const etiqueta = document.createElement('label');
        etiqueta.className = 'foto-opcion';
        const portada = document.createElement('input');
        portada.type = 'radio';
        portada.className = 'form-check-input';
        portada.name = 'portadaFoto';
        portada.value = 'nueva-' + indice;
        portada.checked = portadaNueva === archivo;
        portada.setAttribute('aria-label', 'Usar ' + archivo.name + ' como portada');
        portada.addEventListener('change', () => { portadaNueva = archivo; });
        etiqueta.append(portada, ' Elegir portada');
        const quitar = document.createElement('button');
        quitar.type = 'button';
        quitar.className = 'btn btn-sm btn-outline-secondary';
        quitar.textContent = 'Quitar';
        quitar.setAttribute('aria-label', 'Quitar ' + archivo.name);
        quitar.addEventListener('click', () => {
            elegidas = elegidas.filter(elegida => elegida !== archivo);
            if (portadaNueva === archivo) portadaNueva = null;
            actualizar();
            entrada.focus();
        });
        datos.append(nombre, etiqueta, quitar);
        fila.append(imagen, datos);
        return fila;
    }

    function cantidadGuardada() {
        return guardadas.filter(fila => !fila.querySelector('[name="retirarFoto"]').checked).length;
    }

    function actualizar(mensaje) {
        for (const [archivo, url] of vistas) {
            if (!elegidas.includes(archivo)) {
                URL.revokeObjectURL(url);
                vistas.delete(archivo);
            }
        }
        const transferencia = new DataTransfer();
        for (const foto of elegidas) transferencia.items.add(foto);
        entrada.files = transferencia.files;
        lista.replaceChildren(...elegidas.map(conservar));
        lista.hidden = !elegidas.length;
        estado.classList.toggle('text-danger', Boolean(mensaje));
        const total = cantidadGuardada() + elegidas.length;
        estado.textContent = mensaje || (total ? `${total} de ${maximoFotos} fotografías para guardar.` : '');
    }

    entrada.addEventListener('change', () => {
        const seleccion = Array.from(entrada.files);
        const grande = seleccion.find(archivo => archivo.size === 0 || archivo.size > maximoBytesArchivo);
        if (grande) {
            actualizar('«' + grande.name + '» debe tener contenido y pesar como máximo 3 MB.');
            return;
        }
        const combinadas = [...elegidas, ...seleccion];
        const unicas = [...new Map(combinadas.map(foto => [[foto.name, foto.size, foto.lastModified].join('\0'), foto])).values()];
        if (cantidadGuardada() + unicas.length > maximoFotos) {
            actualizar(`El anuncio admite hasta ${maximoFotos} fotografías. Retira alguna antes de añadir más.`);
            return;
        }
        elegidas = unicas;
        actualizar();
    });

    for (const fila of guardadas) {
        const retiro = fila.querySelector('[name="retirarFoto"]');
        const portada = fila.querySelector('[name="portadaFoto"]');
        portada.addEventListener('change', () => { portadaNueva = null; });
        retiro.addEventListener('change', () => {
            if (!retiro.checked && cantidadGuardada() + elegidas.length > maximoFotos) {
                retiro.checked = true;
                actualizar('Quita una foto nueva antes de conservar esta.');
                return;
            }
            portada.disabled = retiro.checked;
            if (retiro.checked) portada.checked = false;
            fila.classList.toggle('foto-retirada', retiro.checked);
            actualizar();
        });
    }
}

async function enviarConArchivos(evento) {
    const formulario = evento.target;
    if (evento.defaultPrevented || !formulario.matches('[data-formulario-archivos]')) return;
    evento.preventDefault();
    if (formulario.dataset.enviando === 'true') return;
    mostrarErrorArchivos(formulario, '');
    const datos = new FormData(formulario);
    const pdf = datos.get('contrato') ?? datos.get('sustento');
    if (pdf?.name && (pdf.size === 0 || pdf.size > maximoBytesArchivo)) {
        mostrarErrorArchivos(formulario, 'El archivo «' + pdf.name + '» debe tener contenido y pesar como máximo 3 MB.');
        return;
    }
    const boton = formulario.querySelector('[type="submit"]');
    const etiqueta = boton.textContent;
    const cabeceras = { Accept: 'application/json' };
    const token = datos.get('_csrf');
    if (typeof token === 'string') cabeceras['X-CSRF-TOKEN'] = token;
    formulario.dataset.enviando = 'true';
    boton.disabled = true;
    boton.textContent = 'Guardando…';
    try {
        const respuesta = await fetch(formulario.action, {
            method: 'POST', body: datos, headers: cabeceras, mode: 'same-origin', redirect: 'manual'
        });
        if (respuesta.type === 'opaqueredirect') {
            const destino = new URL(formulario.dataset.destino, window.location.href);
            if (destino.origin !== window.location.origin) throw new Error('Destino de carga inválido');
            if (destino.pathname === window.location.pathname && destino.search === window.location.search) {
                // Cambiar solo el fragmento no solicita los datos recién guardados al servidor.
                window.history.replaceState(window.history.state, '', destino);
                window.location.reload();
            } else {
                window.location.assign(destino);
            }
            return;
        }
        const problema = await respuesta.json().catch(() => null);
        const mensajes = {
            403: 'Tu sesión no tiene acceso. Inicia sesión en otra pestaña antes de reintentar.',
            413: 'La carga supera el límite. Selecciona archivos de hasta 3 MB cada uno.',
            429: 'Hay otras cargas en curso. Espera unos segundos e inténtalo nuevamente.'
        };
        mostrarErrorArchivos(formulario, problema?.detail || mensajes[respuesta.status]
            || 'No pudimos guardar los cambios. Revisa los datos e inténtalo nuevamente.');
    } catch {
        mostrarErrorArchivos(formulario, 'Se interrumpió la conexión. Comprueba si se guardaron los cambios antes de reenviar el formulario.');
    } finally {
        formulario.dataset.enviando = 'false';
        boton.disabled = false;
        boton.textContent = etiqueta;
    }
}

function prepararGalerias() {
    for (const galeria of document.querySelectorAll('[data-galeria]')) {
        const imagen = galeria.querySelector('[data-foto-principal]');
        const completa = galeria.querySelector('[data-foto-completa]');
        const miniaturas = [...galeria.querySelectorAll('[data-miniatura]')];
        if (!imagen || !miniaturas.length) continue;
        const contador = galeria.querySelector('[data-contador-fotos]');
        const controles = galeria.querySelector('[data-pasar-fotos]');
        let actual = 0;

        function seleccionar(indice) {
            actual = (indice + miniaturas.length) % miniaturas.length;
            const miniatura = miniaturas[actual];
            for (const otra of miniaturas) otra.removeAttribute('aria-current');
            miniatura.setAttribute('aria-current', 'true');
            imagen.hidden = false;
            imagen.parentElement.querySelector('.foto-ausente')?.setAttribute('aria-hidden', 'true');
            imagen.src = miniatura.href;
            imagen.alt = miniatura.dataset.descripcion;
            completa.href = miniatura.href;
            contador.textContent = 'Foto ' + (actual + 1) + ' de ' + miniaturas.length;
        }

        if (controles) {
            controles.hidden = false;
            controles.querySelector('[data-foto-anterior]').addEventListener('click', () => seleccionar(actual - 1));
            controles.querySelector('[data-foto-siguiente]').addEventListener('click', () => seleccionar(actual + 1));
        }
        for (const [indice, miniatura] of miniaturas.entries()) {
            miniatura.addEventListener('click', evento => {
                if (evento.ctrlKey || evento.shiftKey || evento.metaKey || evento.altKey) return;
                evento.preventDefault();
                seleccionar(indice);
            });
        }
    }
}

document.addEventListener('DOMContentLoaded', () => {
    for (const formulario of document.querySelectorAll('[data-formulario-archivos]')) {
        prepararSustento(formulario);
        prepararFotos(formulario);
    }
    document.addEventListener('submit', enviarConArchivos);
    prepararGalerias();
});
