function verificarAccesoPropietario(evento) {
    if (rolUsuarioActual !== 'PROPIETARIO') {
        if (evento) {
            evento.preventDefault();
        }
        alert("Atención: Para publicar propiedades en San Juan de Lurigancho, debes ingresar con una cuenta con rol Propietario.");
        window.location.href = "/?vista=login";
        return false;
    }
    return true;
}

function ajustarPerfilPublicacion() {
    const perfil = document.getElementById('publicacionPerfil');
    const hijos = document.getElementById('publicacionHijos');
    if (!perfil || !hijos) return;

    const actualizar = () => {
        const sinHijos = perfil.value === 'Pareja o persona sola';
        hijos.readOnly = sinHijos;
        hijos.min = sinHijos ? '0' : '1';
        if (sinHijos) {
            hijos.value = '0';
        } else if (hijos.value === '0') {
            hijos.value = '';
        }
    };
    perfil.addEventListener('change', actualizar);
    actualizar();
}

function contenidoZona(zona, inmuebles) {
    const contenido = document.createElement('section');
    const titulo = document.createElement('h3');
    titulo.className = 'h6 fw-bold';
    titulo.textContent = zona + ', SJL';
    const lista = document.createElement('ul');
    lista.className = 'ps-3 mb-0';
    for (const inmueble of inmuebles) {
        const fila = document.createElement('li');
        const enlace = document.createElement('a');
        enlace.textContent = inmueble.titulo;
        const parametros = new URLSearchParams({
            vista: 'buscar',
            zona,
            soloVerificados: 'true',
            inmueble: inmueble.idInmueble,
            accion: 'ficha'
        });
        enlace.href = '/?' + parametros.toString();
        const precio = document.createElement('span');
        precio.className = 'd-block text-muted';
        precio.textContent = 'S/ ' + inmueble.precioMensualSoles + ' al mes';
        fila.append(enlace, precio);
        lista.append(fila);
    }
    contenido.append(titulo, lista);
    return contenido;
}

function mostrarMapa() {
    const contenedorMapa = document.getElementById('mapaSjl');
    if (!contenedorMapa || typeof L === 'undefined') return;
    const mapa = L.map(contenedorMapa).setView([-11.9995, -76.9960], 13);
    L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', {
        maxZoom: 20,
        attribution: '© Google Maps | My Home SJL'
    }).addTo(mapa);

    const zonas = new Map();
    for (const inmueble of inmueblesMapa ?? []) {
        if (!zonas.has(inmueble.zonaSjl)) zonas.set(inmueble.zonaSjl, []);
        zonas.get(inmueble.zonaSjl).push(inmueble);
    }
    const marcadores = L.featureGroup().addTo(mapa);
    for (const [zona, inmuebles] of zonas) {
        const referencia = inmuebles[0];
        L.marker([referencia.latitud, referencia.longitud], { alt: 'Propiedades en ' + zona, title: zona })
            .addTo(marcadores).bindPopup(contenidoZona(zona, inmuebles), { maxHeight: 220 });
    }
    const limites = marcadores.getBounds();
    if (limites.isValid()) mapa.fitBounds(limites, { padding: [40, 45], maxZoom: 14, animate: false });
}

document.addEventListener('DOMContentLoaded', () => {
    const inicial = document.querySelector('[data-modal-inicial]');
    if (inicial && typeof bootstrap !== 'undefined') {
        const modal = document.getElementById(inicial.dataset.modalInicial);
        if (modal) bootstrap.Modal.getOrCreateInstance(modal).show();
    }
    for (const formulario of document.querySelectorAll('form[data-confirmar-retiro]')) {
        formulario.addEventListener('submit', evento => {
            if (!window.confirm('¿Rechazar el anuncio y cancelar sus visitas futuras?')) evento.preventDefault();
        });
    }
    ajustarPerfilPublicacion();
    mostrarMapa();
});
