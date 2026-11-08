function ajustarPerfilPublicacion() {
    const perfil = document.getElementById('publicacionPerfil');
    const hijos = document.getElementById('publicacionHijos');
    if (!perfil || !hijos) return;

    const actualizar = () => {
        const sinHijos = perfil.value === 'Pareja o persona sola';
        hijos.readOnly = sinHijos;
        hijos.min = sinHijos ? '0' : '1';
        if (sinHijos) hijos.value = '0';
        else if (hijos.value === '0') hijos.value = '';
    };
    perfil.addEventListener('change', actualizar);
    actualizar();
}

function mostrarFotoAusente(imagen) {
    imagen.hidden = true;
    imagen.parentElement?.querySelector('.foto-ausente')?.removeAttribute('aria-hidden');
}

function abrirModalPendiente() {
    const identificador = document.querySelector('[data-modal-inicial]')?.dataset.modalInicial;
    if (!identificador || typeof bootstrap === 'undefined') return;
    const modal = document.getElementById(identificador);
    if (!modal) return;

    const accion = [...document.querySelectorAll('[data-bs-target]')]
        .find(boton => boton.dataset.bsTarget === '#' + identificador);
    modal.addEventListener('hidden.bs.modal', () => accion?.focus(), { once: true });
    bootstrap.Modal.getOrCreateInstance(modal).show();
}

function prepararDialogoRechazo() {
    const dialogo = document.getElementById('rechazoAnuncio');
    if (!dialogo) return;

    const formulario = dialogo.querySelector('form');
    const motivo = formulario.elements.motivo;
    const titulo = dialogo.querySelector('[data-titulo-rechazo]');
    const error = dialogo.querySelector('[data-error-rechazo]');
    const idPrevio = dialogo.dataset.rechazoPrevio;
    const motivoPrevio = motivo.value;

    dialogo.addEventListener('show.bs.modal', evento => {
        const datos = evento.relatedTarget?.dataset;
        if (!datos?.idInmueble) {
            evento.preventDefault();
            return;
        }
        formulario.elements.idInmueble.value = datos.idInmueble;
        formulario.elements.versionInmueble.value = datos.versionInmueble;
        titulo.textContent = datos.tituloAnuncio || 'Anuncio #' + datos.idInmueble;
        const reintento = datos.idInmueble === idPrevio;
        motivo.value = reintento ? motivoPrevio : '';
        if (error) error.hidden = !reintento;
    });
    dialogo.addEventListener('shown.bs.modal', () => motivo.focus());

    if (idPrevio) {
        const botones = document.querySelectorAll('[data-bs-target="#rechazoAnuncio"]');
        [...botones].find(boton => boton.dataset.idInmueble === idPrevio)?.click();
    }
}

function contenidoZona(zona, inmuebles, busqueda) {
    const contenido = document.createElement('section');
    const titulo = document.createElement('h4');
    titulo.className = 'h6 fw-bold';
    titulo.textContent = zona + ', SJL';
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
        precio.textContent = 'S/ ' + formato.format(inmueble.precioMensualSoles) + ' al mes';
        fila.append(enlace, precio);
        lista.append(fila);
    }
    contenido.append(titulo, lista);
    return contenido;
}

function mostrarMapa() {
    const contenedor = document.getElementById('mapaSjl');
    const datos = document.getElementById('datosMapa');
    const aviso = document.getElementById('avisoMapa');
    if (!contenedor || !datos || !aviso) return;

    const noDisponible = () => {
        contenedor.hidden = true;
        aviso.textContent = 'No pudimos mostrar el mapa. Puedes consultar las fichas en la lista.';
        aviso.hidden = false;
    };
    if (typeof L === 'undefined') {
        noDisponible();
        return;
    }

    let inmuebles;
    try {
        inmuebles = JSON.parse(datos.textContent);
    } catch (error) {
        noDisponible();
        return;
    }
    if (!Array.isArray(inmuebles) || !inmuebles.length) {
        noDisponible();
        return;
    }
    const zonas = new Map();
    for (const inmueble of inmuebles) {
        if (!Number.isFinite(inmueble.latitud) || !Number.isFinite(inmueble.longitud)) continue;
        if (!zonas.has(inmueble.zonaSjl)) zonas.set(inmueble.zonaSjl, []);
        zonas.get(inmueble.zonaSjl).push(inmueble);
    }
    if (!zonas.size) {
        noDisponible();
        return;
    }

    const mapa = L.map(contenedor, { scrollWheelZoom: false }).setView([-11.9995, -76.9960], 13);
    const base = L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', {
        maxZoom: 20, attribution: '© Google Maps | My Home SJL'
    });
    let fallos = 0;
    base.on('loading', () => { fallos = 0; });
    base.on('tileerror', () => { fallos++; });
    base.on('load', () => { aviso.hidden = fallos === 0; });
    base.addTo(mapa);
    const marcadores = L.featureGroup().addTo(mapa);
    for (const [zona, inmueblesZona] of zonas) {
        const referencia = inmueblesZona[0];
        const cantidad = inmueblesZona.length;
        const etiqueta = zona + ': ' + cantidad + (cantidad === 1 ? ' inmueble' : ' inmuebles');
        const icono = L.divIcon({ className: 'mapa-marcador', html: String(cantidad), iconSize: [34, 34] });
        const marcador = L.marker([referencia.latitud, referencia.longitud], { icon: icono, title: etiqueta })
            .addTo(marcadores).bindPopup(contenidoZona(zona, inmueblesZona, contenedor.dataset.busqueda), { maxHeight: 230 });
        marcador.getElement()?.setAttribute('aria-label', etiqueta);
    }
    mapa.fitBounds(marcadores.getBounds(), { padding: [36, 36], maxZoom: 14, animate: false });
}

document.addEventListener('error', evento => {
    if (evento.target instanceof HTMLImageElement && evento.target.classList.contains('imagen-inmueble')) {
        mostrarFotoAusente(evento.target);
    }
}, true);
document.addEventListener('DOMContentLoaded', () => {
    for (const imagen of document.querySelectorAll('.imagen-inmueble')) {
        if (imagen.complete && imagen.naturalWidth === 0) mostrarFotoAusente(imagen);
    }
    prepararEnlaceInvitacion();
    prepararDialogoRechazo();
    ajustarPerfilPublicacion();
    mostrarMapa();
    abrirModalPendiente();
});

function prepararEnlaceInvitacion() {
    const campo = document.querySelector('[data-enlace-relativo]');
    if (!campo) return;
    campo.value = new URL(campo.dataset.enlaceRelativo, window.location.origin).href;
    const boton = document.querySelector('[data-copiar-enlace]');
    const estado = document.querySelector('[data-resultado-copia]');
    boton?.addEventListener('click', async () => {
        try {
            await navigator.clipboard.writeText(campo.value);
            if (estado) estado.textContent = 'Enlace copiado.';
        } catch {
            campo.focus();
            campo.select();
            if (estado) estado.textContent = 'Seleccionamos el enlace para que puedas copiarlo.';
        }
    });
}
