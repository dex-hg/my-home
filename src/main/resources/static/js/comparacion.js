function prepararComparacionFavoritos() {
    const formulario = document.querySelector('[data-comparacion-favoritos]');
    if (!formulario) return;

    const selectores = Array.from(formulario.querySelectorAll('select[name="comparar"]'));
    const aviso = formulario.querySelector('#error-seleccion-comparacion');
    const mensajeDuplicado = 'Ya elegiste ese anuncio. Elige otro o deja el campo vacío.';

    function actualizarSeleccion() {
        const elegidos = new Set(selectores.map(selector => selector.value).filter(Boolean));
        const revisados = new Set();
        let primerRepetido = null;

        for (const selector of selectores) {
            const elegido = selector.value;
            for (const opcion of selector.options) {
                opcion.disabled = opcion.value !== elegido && elegidos.has(opcion.value);
            }

            const repetido = elegido !== '' && revisados.has(elegido);
            revisados.add(elegido);
            selector.setCustomValidity(repetido ? mensajeDuplicado : '');
            selector.classList.toggle('is-invalid', repetido);
            if (repetido) {
                selector.setAttribute('aria-invalid', 'true');
                selector.setAttribute('aria-describedby', aviso.id);
                primerRepetido ??= selector;
            } else {
                selector.removeAttribute('aria-invalid');
                selector.removeAttribute('aria-describedby');
            }
        }

        const mensaje = primerRepetido ? mensajeDuplicado : '';
        if (aviso.textContent !== mensaje) aviso.textContent = mensaje;
        return primerRepetido;
    }

    formulario.addEventListener('change', actualizarSeleccion);
    formulario.addEventListener('submit', evento => {
        const repetido = actualizarSeleccion();
        if (!repetido) return;
        evento.preventDefault();
        repetido.reportValidity();
    });
    window.addEventListener('pageshow', actualizarSeleccion);
    actualizarSeleccion();
}

document.addEventListener('DOMContentLoaded', prepararComparacionFavoritos);
