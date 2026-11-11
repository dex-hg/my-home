const MapasViviendas = (() => {
    let limitePendiente;
    const coordenadasValidas = (latitud, longitud) => Number.isFinite(latitud) && Number.isFinite(longitud)
        && Math.abs(latitud) <= 90 && Math.abs(longitud) <= 180;

    function enAnillo(latitud, longitud, anillo) {
        let dentro = false;
        for (let indice = 0, anterior = anillo.length - 1; indice < anillo.length; anterior = indice++) {
            const [inicioX, inicioY] = anillo[anterior];
            const [finX, finY] = anillo[indice];
            const horizontal = finX - inicioX;
            const vertical = finY - inicioY;
            const distancia = Math.hypot(horizontal, vertical);
            const producto = horizontal * (latitud - inicioY) - vertical * (longitud - inicioX);
            if (distancia > 0 && Math.abs(producto) <= 1e-9 * distancia
                && longitud >= Math.min(inicioX, finX) - 1e-9 && longitud <= Math.max(inicioX, finX) + 1e-9
                && latitud >= Math.min(inicioY, finY) - 1e-9 && latitud <= Math.max(inicioY, finY) + 1e-9) return true;
            if ((inicioY > latitud) !== (finY > latitud)
                && longitud < horizontal * (latitud - inicioY) / vertical + inicioX) dentro = !dentro;
        }
        return dentro;
    }

    function contiene(limite, latitud, longitud) {
        if (!coordenadasValidas(latitud, longitud)) return false;
        if (!limite) return null;
        return limite.geometry.coordinates.some(poligono => enAnillo(latitud, longitud, poligono[0])
            && !poligono.slice(1).some(anillo => enAnillo(latitud, longitud, anillo)));
    }

    async function cargarLimite() {
        if (!limitePendiente) {
            limitePendiente = fetch('/datos/limite-sjl.geojson').then(respuesta => {
                if (!respuesta.ok) throw new Error('Límite no disponible');
                return respuesta.json();
            }).then(limite => {
                if (limite?.geometry?.type !== 'MultiPolygon') throw new Error('Límite inválido');
                return limite;
            });
        }
        return limitePendiente;
    }

    function avisar(elemento, texto) {
        if (!elemento) return;
        elemento.textContent = texto;
        elemento.hidden = false;
    }

    async function crear(contenedor, aviso, alternativa = 'Los datos del inmueble siguen disponibles.') {
        if (!contenedor) return null;
        if (typeof L === 'undefined') {
            contenedor.hidden = true;
            avisar(aviso, 'No pudimos cargar el mapa. ' + alternativa);
            return null;
        }
        try {
            const mapa = L.map(contenedor, {
                scrollWheelZoom: false, zoomControl: false, minZoom: 11, maxZoom: 19,
                maxBounds: [[-12.06, -77.05], [-11.84, -76.87]], maxBoundsViscosity: 1,
                zoomAnimation: false, fadeAnimation: false, markerZoomAnimation: false
            }).setView([-11.98, -76.98], 12);
            contenedor.setAttribute('role', 'region');
            L.control.zoom({ zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(mapa);
            mapa.on('popupopen', evento => {
                const cerrar = evento.popup.getElement()?.querySelector('.leaflet-popup-close-button');
                cerrar?.setAttribute('aria-label', 'Cerrar información de las viviendas');
                cerrar?.setAttribute('title', 'Cerrar información');
            });
            const base = L.tileLayer(contenedor.dataset.baldosasUrl, {
                maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">OpenStreetMap</a>'
            });
            let fallos = 0;
            base.on('loading', () => { fallos = 0; });
            base.on('tileerror', () => { fallos++; avisar(aviso, 'El mapa base no está disponible. ' + alternativa); });
            base.on('load', () => { if (!fallos && aviso) aviso.hidden = true; });
            base.addTo(mapa);
            let limite = null;
            try {
                limite = await cargarLimite();
                L.geoJSON(limite, {
                    interactive: false,
                    style: { color: getComputedStyle(document.documentElement).getPropertyValue('--verde').trim(), weight: 1.5, fillOpacity: .035 },
                    attribution: 'Límite de referencia: <a href="https://geoespacial.inei.gob.pe/" target="_blank" rel="noopener noreferrer">INEI</a>'
                }).addTo(mapa);
            } catch {
                avisar(aviso, 'No pudimos mostrar el contorno de SJL. ' + alternativa);
            }
            return { mapa, limite };
        } catch {
            contenedor.hidden = true;
            avisar(aviso, 'No pudimos iniciar el mapa. ' + alternativa);
            return null;
        }
    }
    return { crear, contiene, coordenadasValidas, avisar };
})();
