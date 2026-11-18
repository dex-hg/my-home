async function prepararSelectorUbicacion(selector) {
    const latitud = selector.querySelector('[data-latitud]');
    const longitud = selector.querySelector('[data-longitud]');
    const confirmacion = selector.querySelector('[data-confirmar-ubicacion]');
    const estado = selector.querySelector('[data-estado-ubicacion]');
    const contenedor = selector.querySelector('[data-mapa-editor]');
    const botonCentro = selector.querySelector('[data-usar-centro]');
    const detalles = latitud.closest('details');
    let contexto;
    let marcador;

    const leerPunto = () => latitud.value.trim() && longitud.value.trim()
        ? { latitud: Number(latitud.value), longitud: Number(longitud.value) } : null;
    const puntoValido = punto => punto && MapasViviendas.coordenadasValidas(punto.latitud, punto.longitud)
        && MapasViviendas.contiene(contexto?.limite, punto.latitud, punto.longitud) !== false;

    function validarPunto(evento) {
        if (evento.defaultPrevented || puntoValido(leerPunto())) return;
        evento.preventDefault();
        selector.dispatchEvent(new Event('ubicacion-invalida', { bubbles: true }));
        estado.textContent = 'Selecciona una ubicación dentro de SJL antes de continuar.';
        estado.classList.add('text-danger');
        if (contexto) contenedor.focus();
        else { detalles.open = true; latitud.focus(); }
    }

    function actualizarPunto(punto, nuevo = true, centrar = false) {
        if (nuevo) confirmacion.checked = false;
        if (punto && Number.isFinite(punto.latitud) && Number.isFinite(punto.longitud)) {
            latitud.value = String(punto.latitud);
            longitud.value = String(punto.longitud);
        }
        const valido = puntoValido(punto);
        confirmacion.disabled = !valido;
        if (!valido) {
            if (marcador) { marcador.remove(); marcador = null; }
            estado.textContent = punto ? 'El punto está fuera de San Juan de Lurigancho o sus coordenadas no son válidas.' : 'Selecciona un punto en el mapa o ingresa sus coordenadas.';
            estado.classList.toggle('text-danger', Boolean(punto));
            return;
        }
        latitud.value = String(punto.latitud);
        longitud.value = String(punto.longitud);
        estado.textContent = 'Punto seleccionado: ' + punto.latitud.toFixed(7) + ', ' + punto.longitud.toFixed(7) + '. Confirma la ubicación antes de guardar.';
        estado.classList.remove('text-danger');
        if (!contexto) return;
        if (!marcador) {
            marcador = L.marker([punto.latitud, punto.longitud], { draggable: true, autoPan: true, title: 'Ubicación de tu propiedad', alt: 'Ubicación de tu propiedad' }).addTo(contexto.mapa);
            marcador.on('dragend', () => {
                const posicion = marcador.getLatLng();
                actualizarPunto({ latitud: Number(posicion.lat.toFixed(7)), longitud: Number(posicion.lng.toFixed(7)) });
            });
        } else marcador.setLatLng([punto.latitud, punto.longitud]);
        if (centrar) contexto.mapa.setView([punto.latitud, punto.longitud], 17, { animate: false });
    }

    selector.addEventListener('validar-ubicacion', validarPunto);
    selector.closest('form')?.addEventListener('submit', validarPunto);
    for (const campo of [latitud, longitud]) campo.addEventListener('input', () => actualizarPunto(leerPunto()));
    document.getElementById('publicacion-direccionReferencia')?.addEventListener('input', () => { confirmacion.checked = false; });
    actualizarPunto(leerPunto(), false);

    contenedor.dataset.baldosasUrl = selector.dataset.baldosasUrl;
    botonCentro.disabled = true;
    contexto = await MapasViviendas.crear(contenedor, selector.querySelector('[data-aviso-mapa]'),
        'Puedes ingresar las coordenadas manualmente.');
    botonCentro.disabled = !contexto;
    if (contexto) {
        const ajustarMapa = () => contexto.mapa.invalidateSize({ pan: false });
        selector.addEventListener('mostrar-ubicacion', ajustarMapa);
        if (!selector.closest('[hidden]')) ajustarMapa();
    } else {
        detalles.open = true;
    }

    contexto?.mapa.on('click', evento => {
        const punto = { latitud: Number(evento.latlng.lat.toFixed(7)), longitud: Number(evento.latlng.lng.toFixed(7)) };
        latitud.value = String(punto.latitud);
        longitud.value = String(punto.longitud);
        actualizarPunto(punto);
    });
    botonCentro.addEventListener('click', () => {
        if (!contexto) return;
        const centro = contexto.mapa.getCenter();
        const punto = { latitud: Number(centro.lat.toFixed(7)), longitud: Number(centro.lng.toFixed(7)) };
        latitud.value = String(punto.latitud);
        longitud.value = String(punto.longitud);
        actualizarPunto(punto);
    });
    actualizarPunto(leerPunto(), false, true);
    prepararBusquedaDireccion(selector, punto => actualizarPunto(punto, true, true));
}

function prepararBusquedaDireccion(selector, seleccionar) {
    const consulta = selector.querySelector('[data-consulta-direccion]');
    const boton = selector.querySelector('[data-buscar-direccion]');
    const estado = selector.querySelector('[data-estado-busqueda]');
    const lista = selector.querySelector('[data-resultados-direccion]');
    let buscando = false;

    async function buscar() {
        if (buscando) return;
        const texto = consulta.value.trim();
        lista.replaceChildren();
        lista.hidden = true;
        if (texto.length < 3 || texto.length > 160) {
            estado.textContent = 'Escribe entre 3 y 160 caracteres para buscar.';
            consulta.focus();
            return;
        }
        buscando = true;
        boton.disabled = true;
        boton.textContent = 'Buscando…';
        estado.textContent = 'Buscando referencias dentro de San Juan de Lurigancho.';
        const cancelacion = new AbortController();
        const espera = setTimeout(() => cancelacion.abort(), 8000);
        try {
            const respuesta = await fetch('/ubicaciones/buscar?' + new URLSearchParams({ direccion: texto }), {
                signal: cancelacion.signal, headers: { Accept: 'application/json' }
            });
            if (!respuesta.ok) {
                estado.textContent = respuesta.status === 429 ? 'Espera un momento antes de buscar otra dirección.'
                    : 'No pudimos buscar la dirección. Puedes seleccionar el punto en el mapa o ingresar coordenadas.';
                return;
            }
            const encontrados = await respuesta.json();
            if (consulta.value.trim() !== texto) { estado.textContent = 'La consulta cambió. Vuelve a buscar.'; return; }
            if (!Array.isArray(encontrados)) throw new Error('Respuesta no válida');
            for (const resultado of encontrados.slice(0, 5)) {
                if (!MapasViviendas.coordenadasValidas(resultado.latitud, resultado.longitud) || typeof resultado.etiqueta !== 'string') continue;
                const fila = document.createElement('li');
                const elegir = document.createElement('button');
                elegir.type = 'button';
                elegir.textContent = resultado.etiqueta;
                elegir.addEventListener('click', () => {
                    seleccionar({ latitud: resultado.latitud, longitud: resultado.longitud });
                    lista.hidden = true;
                    estado.textContent = 'Referencia seleccionada. Ajusta el marcador al lugar de tu propiedad.';
                    selector.querySelector('[data-mapa-editor]').focus();
                });
                fila.append(elegir);
                lista.append(fila);
            }
            lista.hidden = !lista.children.length;
            estado.textContent = lista.hidden ? 'No encontramos referencias en SJL. Prueba con una calle cercana o coloca el marcador.' : 'Elige una referencia y ajusta el punto.';
        } catch {
            estado.textContent = 'La búsqueda no está disponible. Puedes seleccionar el punto en el mapa o ingresar coordenadas.';
        } finally {
            clearTimeout(espera);
            buscando = false;
            boton.disabled = false;
            boton.textContent = 'Buscar dirección';
        }
    }
    boton.addEventListener('click', buscar);
    consulta.addEventListener('keydown', evento => { if (evento.key === 'Enter') { evento.preventDefault(); buscar(); } });
}

document.addEventListener('DOMContentLoaded', () => {
    for (const selector of document.querySelectorAll('[data-selector-ubicacion]')) {
        const preparar = () => prepararSelectorUbicacion(selector).catch(() => {
            const aviso = selector.querySelector('[data-aviso-mapa]');
            MapasViviendas.avisar(aviso, 'No pudimos preparar el selector. Puedes ingresar las coordenadas manualmente.');
            selector.querySelector('details').open = true;
        });
        if (selector.closest('[hidden]')) selector.addEventListener('mostrar-ubicacion', preparar, { once: true });
        else preparar();
    }
});
