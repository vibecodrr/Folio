const stage = document.querySelector('.stage');
const previews = document.querySelectorAll('[data-screen]');
function select(screen) {
  stage.dataset.front = screen;
  previews.forEach(item => item.setAttribute('aria-pressed', item.dataset.screen === screen));
}
previews.forEach(item => item.addEventListener('click', () => select(item.dataset.screen)));
select('route');
