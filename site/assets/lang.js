(function () {
  var links = document.querySelectorAll('[data-lang]');
  for (var i = 0; i < links.length; i++) {
    links[i].addEventListener('click', function (event) {
      var lang = event.currentTarget.getAttribute('data-lang');
      try {
        localStorage.setItem('bilanpdf-lang', lang);
      } catch (e) {
        // Storage may be unavailable (private mode); navigation still works.
      }
    });
  }
}());
