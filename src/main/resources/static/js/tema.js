(() => {
    const sistema = window.matchMedia('(prefers-color-scheme: dark)');
    const opciones = new Set(['claro', 'oscuro', 'sistema']);
    let preferencia = 'sistema';
    try {
        const guardada = localStorage.getItem('myhome.tema');
        if (opciones.has(guardada)) preferencia = guardada;
    } catch {
        preferencia = 'sistema';
    }
    const aplicar = () => {
        const oscuro = preferencia === 'oscuro' || (preferencia === 'sistema' && sistema.matches);
        document.documentElement.dataset.bsTheme = oscuro ? 'dark' : 'light';
        for (const selector of document.querySelectorAll('[data-selector-tema]')) {
            selector.value = preferencia;
        }
    };
    aplicar();
    sistema.addEventListener('change', aplicar);
    document.addEventListener('DOMContentLoaded', () => {
        for (const selector of document.querySelectorAll('[data-selector-tema]')) {
            selector.value = preferencia;
            selector.addEventListener('change', () => {
                preferencia = opciones.has(selector.value) ? selector.value : 'sistema';
                try { localStorage.setItem('myhome.tema', preferencia); } catch { /* Se mantiene durante esta visita. */ }
                aplicar();
            });
        }
    });
})();
