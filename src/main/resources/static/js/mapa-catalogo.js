function contenidoMarcador(inmuebles, busqueda, estacion) {
    const contenido = document.createElement('section');
    const titulo = document.createElement('h4');
    titulo.className = 'h6 fw-bold';
    titulo.textContent = inmuebles.length === 1 ? inmuebles[0].zonaSjl + ', SJL' : inmuebles.length + ' viviendas cercanas';
    const lista = document.createElement('ul');
    lista.className = 'mapa-enlaces';
    const formato = new Intl.NumberFormat('es-PE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    for (const inmueble of inmuebles) {
        const fila = document.createElement('li');
        const enlace = document.createElement('a');
        enlace.textContent = inmueble.titulo;
        const ruta = new URL(busqueda, window.location.origin);
        ruta.searchParams.set('inmueble', inmueble.idInmueble);
        ruta.searchParams.set('accion', 'ficha');
        enlace.href = ruta.pathname + ruta.search;
        const precio = document.createElement('span');
        precio.className = 'd-block text-body-secondary';
        precio.textContent = 'Renta de S/ ' + formato.format(inmueble.precioMensualSoles) + ' al mes';
        fila.append(enlace, precio);
        if (estacion && Number.isInteger(inmueble.distanciaEstacionMetros)) {
            const distancia = document.createElement('span');
            distancia.className = 'd-block text-body-secondary';
            distancia.textContent = inmueble.distanciaEstacionMetros + ' m en línea recta a ' + estacion;
            fila.append(distancia);
        }
        lista.append(fila);
    }
    contenido.append(titulo, lista);
    return contenido;
}

async function prepararMapaCatalogo() {
    const contenedor = document.getElementById('mapaSjl');
    const datos = document.getElementById('datosMapa');
    const aviso = document.getElementById('avisoMapa');
    if (!contenedor || !datos) return;
    let inmuebles;
    try { inmuebles = JSON.parse(datos.textContent); }
    catch { MapasViviendas.avisar(aviso, 'No pudimos leer las ubicaciones. La lista sigue disponible.'); return; }
    if (!Array.isArray(inmuebles)) return;
    inmuebles = inmuebles.filter(inmueble => MapasViviendas.coordenadasValidas(inmueble.latitud, inmueble.longitud));
    if (!inmuebles.length) return;
    const contexto = await MapasViviendas.crear(contenedor, aviso, 'Puedes abrir las fichas desde la lista de resultados.');
    if (!contexto) return;
    const mapa = contexto.mapa;
    const marcadores = L.layerGroup().addTo(mapa);
    mapa.fitBounds(L.latLngBounds(inmuebles.map(inmueble => [inmueble.latitud, inmueble.longitud])), { padding: [40, 40], maxZoom: 17, animate: false });

    function dibujar() {
        marcadores.clearLayers();
        const grupos = new Map();
        for (const inmueble of inmuebles) {
            const posicion = mapa.project([inmueble.latitud, inmueble.longitud], mapa.getZoom());
            const clave = Math.floor(posicion.x / 52) + ':' + Math.floor(posicion.y / 52);
            if (!grupos.has(clave)) grupos.set(clave, []);
            grupos.get(clave).push(inmueble);
        }
        for (const grupo of grupos.values()) {
            const latitud = grupo.reduce((suma, inmueble) => suma + inmueble.latitud, 0) / grupo.length;
            const longitud = grupo.reduce((suma, inmueble) => suma + inmueble.longitud, 0) / grupo.length;
            const agrupado = grupo.length > 1;
            const etiqueta = agrupado ? grupo.length + ' viviendas cercanas. Acerca el mapa o consulta sus fichas.' : grupo[0].titulo + '. Abrir ficha del inmueble.';
            const icono = L.divIcon({ className: 'mapa-marcador' + (agrupado ? ' mapa-agrupado' : ''),
                html: agrupado ? String(grupo.length) : '<span aria-hidden="true">●</span>', iconSize: [36, 36] });
            const marcador = L.marker([latitud, longitud], { icon: icono, title: etiqueta })
                .addTo(marcadores)
                .bindPopup(contenidoMarcador(grupo, contenedor.dataset.busqueda, contenedor.dataset.estacion), { maxHeight: 240 });
            marcador.getElement()?.setAttribute('aria-label', etiqueta);
        }
    }
    mapa.on('zoomend', dibujar);
    dibujar();
}

async function prepararMapaConsulta(contenedor) {
    const latitud = Number(contenedor.dataset.latitud);
    const longitud = Number(contenedor.dataset.longitud);
    const aviso = contenedor.parentElement.querySelector('[data-aviso-consulta]');
    if (!MapasViviendas.coordenadasValidas(latitud, longitud)) {
        MapasViviendas.avisar(aviso, 'La ubicación registrada no tiene coordenadas válidas.');
        return;
    }
    const contexto = await MapasViviendas.crear(contenedor, aviso);
    if (!contexto) return;
    contexto.mapa.setView([latitud, longitud], 17, { animate: false });
    L.marker([latitud, longitud], { title: 'Ubicación confirmada del inmueble', alt: 'Ubicación confirmada del inmueble' }).addTo(contexto.mapa);
}

document.addEventListener('DOMContentLoaded', () => {
    prepararMapaCatalogo().catch(() => MapasViviendas.avisar(document.getElementById('avisoMapa'), 'No pudimos mostrar el mapa. La lista sigue disponible.'));
    for (const contenedor of document.querySelectorAll('[data-mapa-consulta]')) {
        prepararMapaConsulta(contenedor).catch(() => MapasViviendas.avisar(
            contenedor.parentElement.querySelector('[data-aviso-consulta]'), 'No pudimos mostrar el mapa. Los datos del inmueble siguen disponibles.'));
    }
});
