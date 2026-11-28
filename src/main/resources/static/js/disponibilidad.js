function prepararSeleccionDeTurno(selector) {
    const formulario = selector.form;
    const horas = formulario.querySelector('[data-selector-turno]');
    const opcionesPorDia = new Map([...horas.querySelectorAll('optgroup')]
        .map(grupo => [grupo.dataset.fecha, [...grupo.children]]));
    const primera = horas.options[0];

    function mostrarHoras(conservar = '') {
        const opciones = opcionesPorDia.get(selector.value) ?? [];
        horas.replaceChildren(primera, ...opciones);
        horas.disabled = !opciones.length;
        horas.value = opciones.some(opcion => opcion.value === conservar) ? conservar : '';
    }

    selector.closest('[data-dia-visita]').hidden = false;
    selector.disabled = false;
    selector.required = true;
    formulario.querySelector('[data-etiqueta-turno]').textContent = 'Hora (24 h)';
    selector.addEventListener('change', () => mostrarHoras());
    mostrarHoras(horas.value);
    prepararConfirmacionReserva(formulario, selector, horas);
}

function prepararConfirmacionReserva(formulario, dias, horas) {
    const campos = formulario.querySelector('[data-campos-reserva]');
    const confirmacion = formulario.querySelector('[data-confirmacion-reserva]');
    const horario = confirmacion.querySelector('[data-horario-reserva]');
    const continuar = campos.querySelector('[data-revisar-reserva]');
    continuar.textContent = 'Continuar';

    function mostrarFormulario() {
        confirmacion.hidden = true;
        campos.hidden = false;
    }

    formulario.addEventListener('submit', evento => {
        if (!confirmacion.hidden) return;
        evento.preventDefault();
        const dia = dias.selectedOptions[0].textContent.trim();
        const hora = horas.selectedOptions[0].textContent.trim();
        horario.textContent = `¿Confirmas la visita para el ${dia}, de ${hora} (hora de Lima)?`;
        campos.hidden = true;
        confirmacion.hidden = false;
        horario.focus();
    });
    confirmacion.querySelector('[data-cancelar-reserva]').addEventListener('click', () => {
        mostrarFormulario();
        continuar.focus();
    });
    formulario.closest('.modal').addEventListener('hidden.bs.modal', mostrarFormulario);
}

function prepararEditorFranjas(editor) {
    const lista = editor.querySelector('[data-lista-franjas]');
    const agregar = editor.querySelector('[data-agregar-franja]');
    const plantilla = editor.querySelector('template');
    const maximo = Number(editor.dataset.maximoFranjas);

    function actualizarBoton() { agregar.hidden = lista.children.length >= maximo; }

    for (const boton of lista.querySelectorAll('[data-quitar-franja]')) boton.hidden = false;
    actualizarBoton();
    agregar.addEventListener('click', () => {
        const fila = plantilla.content.firstElementChild.cloneNode(true);
        lista.append(fila);
        fila.querySelector('[data-quitar-franja]').hidden = false;
        fila.querySelector('input').focus();
        actualizarBoton();
    });
    lista.addEventListener('click', evento => {
        const boton = evento.target.closest('[data-quitar-franja]');
        if (!boton) return;
        const fila = boton.closest('[data-fila-franja]');
        const siguiente = fila.nextElementSibling ?? fila.previousElementSibling;
        fila.remove();
        actualizarBoton();
        (siguiente?.querySelector('input') ?? agregar).focus();
    });
}

function prepararModalidadHorario(selector) {
    const formulario = selector.form;
    const horario = formulario.querySelector('[data-horario-personalizado]');
    const predeterminado = formulario.querySelector('[data-horario-predeterminado]');
    function actualizar() {
        const editar = ['propio', 'horario'].includes(selector.value);
        horario.hidden = !editar;
        if (predeterminado) predeterminado.hidden = editar;
        for (const entrada of horario.querySelectorAll('input')) entrada.disabled = !editar;
    }
    selector.addEventListener('change', actualizar);
    actualizar();
}

document.addEventListener('DOMContentLoaded', () => {
    for (const selector of document.querySelectorAll('[data-selector-dia]')) prepararSeleccionDeTurno(selector);
    for (const editor of document.querySelectorAll('[data-editor-franjas]')) prepararEditorFranjas(editor);
    for (const selector of document.querySelectorAll('[data-seleccion-horario]')) prepararModalidadHorario(selector);
});
