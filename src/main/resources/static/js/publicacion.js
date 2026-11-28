function prepararCantidadPublicacion(opcion, grupo, valorSinCantidad) {
    const cantidad = grupo.querySelector('input');
    let cantidadPrevia = '';

    const sincronizar = () => {
        const sinCantidad = opcion.value === valorSinCantidad;
        const ocultar = sinCantidad || !opcion.value;
        if (ocultar) {
            if (!cantidad.readOnly && cantidad.value !== '0') cantidadPrevia = cantidad.value;
            cantidad.min = '0';
            cantidad.value = sinCantidad ? '0' : '';
        } else {
            cantidad.min = '1';
            if (cantidad.readOnly || cantidad.value === '0') cantidad.value = cantidadPrevia;
        }
        cantidad.readOnly = ocultar;
        grupo.hidden = ocultar;
    };

    opcion.addEventListener('change', sincronizar);
    sincronizar();
}

function prepararPasosPublicacion(formulario) {
    const pasos = Array.from(formulario.querySelectorAll('[data-paso-publicacion]'));
    const indicador = formulario.querySelector('[data-indicador-publicacion]');
    const anterior = formulario.querySelector('[data-paso-anterior]');
    const siguiente = formulario.querySelector('[data-paso-siguiente]');
    const guardar = formulario.querySelector('button[type="submit"]');
    const selectorUbicacion = formulario.querySelector('[data-selector-ubicacion]');
    const pasoUbicacion = pasos.findIndex(paso => paso.contains(selectorUbicacion));
    const ultimoPaso = pasos.length - 1;
    let actual = 0;

    function mostrarPaso(indice, enfocar = true) {
        actual = indice;
        pasos.forEach((paso, posicion) => { paso.hidden = posicion !== actual; });
        Array.from(indicador.children).forEach((elemento, posicion) => {
            elemento.toggleAttribute('data-paso-completado', posicion < actual);
            if (posicion === actual) elemento.setAttribute('aria-current', 'step');
            else elemento.removeAttribute('aria-current');
        });
        anterior.hidden = actual === 0;
        siguiente.hidden = actual === ultimoPaso;
        guardar.hidden = actual !== ultimoPaso;
        if (actual === pasoUbicacion) selectorUbicacion.dispatchEvent(new Event('mostrar-ubicacion'));
        if (enfocar) {
            pasos[actual].querySelector('h2').focus({ preventScroll: true });
            indicador.scrollIntoView({ block: 'start' });
        }
    }

    function validarPaso(indice) {
        const campos = pasos[indice].querySelectorAll('input, select, textarea');
        const invalido = Array.from(campos).find(campo => campo.willValidate && !campo.validity.valid);
        if (invalido) {
            if (actual !== indice) mostrarPaso(indice, false);
            const detalles = invalido.closest('details');
            if (detalles) detalles.open = true;
            indicarErrorPublicacion(invalido, invalido.validationMessage);
            invalido.reportValidity();
            return false;
        }
        return indice !== pasoUbicacion
            || selectorUbicacion.dispatchEvent(new Event('validar-ubicacion', { cancelable: true }));
    }

    function avanzar() {
        if (actual < ultimoPaso && formulario.dataset.enviando !== 'true' && validarPaso(actual)) {
            mostrarPaso(actual + 1);
        }
    }

    prepararCantidadPublicacion(formulario.querySelector('[data-perfil-publicacion]'),
        formulario.querySelector('[data-cantidad-hijos]'), 'Pareja o persona sola');
    prepararCantidadPublicacion(formulario.querySelector('[data-mascotas-publicacion]'),
        formulario.querySelector('[data-cantidad-mascotas]'), 'Sin mascotas');
    anterior.addEventListener('click', () => {
        if (actual > 0 && formulario.dataset.enviando !== 'true') mostrarPaso(actual - 1);
    });
    siguiente.addEventListener('click', avanzar);
    formulario.addEventListener('ubicacion-invalida', () => {
        if (actual !== pasoUbicacion) mostrarPaso(pasoUbicacion, false);
    });
    formulario.addEventListener('submit', evento => {
        if (actual !== ultimoPaso) {
            evento.preventDefault();
            avanzar();
            return;
        }
        if (!pasos.every((paso, indice) => validarPaso(indice))) evento.preventDefault();
    });

    formulario.noValidate = true;
    indicador.hidden = false;
    mostrarPaso(0, false);
    for (const enlace of formulario.querySelectorAll('[data-resumen-publicacion] a[href^="#"]')) {
        const campo = document.getElementById(enlace.hash.slice(1));
        const indice = pasos.findIndex(paso => paso.contains(campo));
        if (!campo || indice < 0) continue;
        indicarErrorPublicacion(campo, enlace.textContent);
        enlace.addEventListener('click', evento => {
            evento.preventDefault();
            mostrarPaso(indice, false);
            const detalles = campo.closest('details');
            if (detalles) detalles.open = true;
            if (!campo.closest('[hidden]')) campo.focus();
            else pasos[indice].querySelector('h2').focus();
        });
    }
    formulario.addEventListener('input', evento => {
        const campo = evento.target;
        if (campo.matches('[data-validacion-publicacion]') && campo.validity.valid) indicarErrorPublicacion(campo, '');
    });
}

function indicarErrorPublicacion(campo, mensaje) {
    if (!campo.id) return;
    const identificador = campo.id + '-error';
    const descripciones = new Set((campo.getAttribute('aria-describedby') || '').split(/\s+/).filter(Boolean));
    let aviso = document.getElementById(identificador);
    if (mensaje) {
        if (!aviso) {
            aviso = document.createElement('span');
            aviso.id = identificador;
            aviso.className = 'form-text text-danger d-block w-100';
            campo.after(aviso);
        }
        aviso.textContent = mensaje;
        descripciones.add(identificador);
        campo.setAttribute('aria-invalid', 'true');
        campo.toggleAttribute('data-validacion-publicacion', true);
    } else {
        aviso?.remove();
        descripciones.delete(identificador);
        campo.removeAttribute('aria-invalid');
        campo.removeAttribute('data-validacion-publicacion');
    }
    if (descripciones.size) campo.setAttribute('aria-describedby', [...descripciones].join(' '));
    else campo.removeAttribute('aria-describedby');
}

function prepararDatosFicha(grupo) {
    const tipo = grupo.querySelector('[data-tipo-vivienda]');
    const area = grupo.querySelector('[data-area-vivienda]');
    const habitaciones = grupo.querySelector('[data-habitaciones-vivienda]');
    const camposCuarto = grupo.querySelector('[data-campos-cuarto]');
    const actualizarTipo = () => {
        const cuarto = tipo.value === 'CUARTO';
        area.min = tipo.selectedOptions[0]?.dataset.minimoArea || '20';
        habitaciones.max = cuarto ? '1' : '10';
        camposCuarto.hidden = !cuarto;
        camposCuarto.querySelectorAll('input, select').forEach(campo => {
            campo.required = cuarto;
            campo.disabled = !cuarto;
        });
    };
    tipo.addEventListener('change', actualizarTipo);
    actualizarTipo();

    grupo.querySelectorAll('[data-servicio-vivienda]').forEach(servicio => {
        const modo = servicio.querySelector('select');
        const cargo = servicio.querySelector('[data-cargo-fijo]');
        const importe = cargo.querySelector('input');
        const actualizarCobro = () => {
            const fijo = modo.value === 'FIJO';
            cargo.hidden = !fijo;
            importe.required = fijo;
            importe.disabled = !fijo;
        };
        modo.addEventListener('change', actualizarCobro);
        actualizarCobro();
    });
}

document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('[data-datos-ficha]').forEach(prepararDatosFicha);
    const formulario = document.querySelector('[data-publicacion-por-pasos]');
    if (formulario) prepararPasosPublicacion(formulario);
});
