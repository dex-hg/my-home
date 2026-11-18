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
            indicador.scrollIntoView({ block: 'nearest' });
        }
    }

    function validarPaso(indice) {
        const campos = pasos[indice].querySelectorAll('input, select, textarea');
        const invalido = Array.from(campos).find(campo => campo.willValidate && !campo.validity.valid);
        if (invalido) {
            if (actual !== indice) mostrarPaso(indice, false);
            const detalles = invalido.closest('details');
            if (detalles) detalles.open = true;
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
}

document.addEventListener('DOMContentLoaded', () => {
    const formulario = document.querySelector('[data-publicacion-por-pasos]');
    if (formulario) prepararPasosPublicacion(formulario);
});
