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

function exigirInicioSesionParaCita(evento) {
    if (evento) {
        evento.preventDefault();
    }
    alert("Atención: Para agendar una visita presencial o calificar un inmueble, primero debes iniciar sesión o crear tu cuenta de usuario en My Home.");
    window.location.href = "/?vista=login";
    return false;
}

function mostrarOcultarCantidad(selector, selectorContenedor) {
    const contenidoModal = selector.closest('.modal-body');
    if (!contenidoModal) return;
    const bloque = contenidoModal.querySelector(selectorContenedor);
    if (!bloque) return;
    bloque.style.display = selector.value === 'Sí' ? 'flex' : 'none';
}

document.addEventListener("DOMContentLoaded", function () {
    const contenedorMapa = document.getElementById('mapaSjl');
    if (!contenedorMapa) return;

    const mapa = L.map(contenedorMapa).setView([-11.9995, -76.9960], 13);
    L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', {
        maxZoom: 20,
        attribution: '© Google Maps | My Home SJL'
    }).addTo(mapa);

    for (const inmueble of inmueblesMapa) {
        if (!inmueble.latitud || !inmueble.longitud) continue;
        const marcador = L.marker([inmueble.latitud, inmueble.longitud]).addTo(mapa);
        marcador.bindPopup(
            "<strong>" + inmueble.titulo + "</strong><br>" +
            "📍 " + inmueble.zonaSjl + ", SJL<br>" +
            "<span style='color:#1e5be0;font-weight:bold;'>S/ " + inmueble.precioMensualSoles + " /mes</span><br>" +
            "👨‍👩‍👧‍👦 Hasta " + inmueble.cantidadMaxHijos + " hijos | 🐾 Hasta " + inmueble.cantidadMaxMascotas + " mascotas<br>" +
            "<span style='color:#059669;font-weight:bold;'>" + inmueble.selloVerificacion + "</span><br>" +
            "<a href='/?vista=buscar&zona=" + encodeURIComponent(inmueble.zonaSjl) + "' class='btn btn-sm btn-primary text-white mt-2'>Ver en Buscador</a>"
        );
    }
});
