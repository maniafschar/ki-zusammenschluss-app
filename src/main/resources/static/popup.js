(function () {
	const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
	const states = new WeakMap();

	function open(dialog) {
		if (!dialog || typeof dialog.showModal !== 'function') return false;
		let state = states.get(dialog);
		if (!state) {
			state = { frame: null, timer: null, closing: false };
			states.set(dialog, state);
		}
		clearTimeout(state.timer);
		state.closing = false;
		if (state.frame !== null) cancelAnimationFrame(state.frame);
		if (!dialog.open) dialog.showModal();
		dialog.getBoundingClientRect();
		state.frame = requestAnimationFrame(() => {
			state.frame = null;
			if (dialog.open) dialog.classList.add('is-open');
		});
		return true;
	}

	function close(dialog) {
		if (!dialog?.open) return;
		const state = states.get(dialog);
		if (!state || state.closing) return;
		if (state?.frame !== null && state?.frame !== undefined) {
			cancelAnimationFrame(state.frame);
			state.frame = null;
		}
		const wasOpen = dialog.classList.contains('is-open');
		dialog.classList.remove('is-open');
		if (reducedMotion.matches || !wasOpen) {
			dialog.close();
			return;
		}
		state.closing = true;
		clearTimeout(state.timer);
		state.timer = setTimeout(() => {
			if (dialog.open && !dialog.classList.contains('is-open')) dialog.close();
		}, 250);
	}

	document.querySelectorAll('dialog.site-popup').forEach((dialog) => {
		dialog.addEventListener('cancel', (event) => {
			event.preventDefault();
			close(dialog);
		});
		dialog.addEventListener('transitionend', (event) => {
			const state = states.get(dialog);
			if (event.target !== dialog || event.propertyName !== 'opacity'
					|| !state?.closing || dialog.classList.contains('is-open')) return;
			clearTimeout(state.timer);
			if (dialog.open) dialog.close();
		});
		if (dialog.hasAttribute('data-popup-close-on-click')) {
			dialog.addEventListener('click', () => close(dialog));
		}
		dialog.querySelectorAll('[data-popup-close]').forEach((button) => {
			button.addEventListener('click', () => close(dialog));
		});
	});

	document.querySelectorAll('[data-popup]').forEach((link) => {
		const dialog = document.getElementById(link.dataset.popup);
		if (!dialog || typeof dialog.showModal !== 'function') return;
		link.setAttribute('aria-haspopup', 'dialog');
		link.addEventListener('click', (event) => {
			if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
			if (open(dialog)) event.preventDefault();
		});
	});

	window.siteDialogs = { open };
})();
