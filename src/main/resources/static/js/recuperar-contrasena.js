(() => {
    const formulario = document.getElementById('formularioEnlace');
    if (!formulario || !window.location.hash) return;

    const token = new URLSearchParams(window.location.hash.slice(1)).get('token');
    window.history.replaceState(null, '', window.location.pathname);
    if (!token || !/^[A-Za-z0-9_-]{43}$/.test(token)) return;

    formulario.elements.namedItem('token').value = token;
    formulario.hidden = true;
    document.getElementById('estadoEnlace').hidden = false;
    formulario.requestSubmit();
})();
