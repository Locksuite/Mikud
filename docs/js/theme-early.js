/* Runs synchronously in <head> before CSS paint to avoid theme/language flash. */
(function () {
  var lang = "he";
  var theme = "light";
  try {
    var savedLang = localStorage.getItem("mikud-lang");
    if (savedLang === "en" || savedLang === "he") lang = savedLang;
    var savedTheme = localStorage.getItem("mikud-theme");
    if (savedTheme === "dark" || savedTheme === "light") theme = savedTheme;
  } catch (e) {}

  var html = document.documentElement;
  html.setAttribute("data-lang", lang);
  html.setAttribute("data-theme", theme);
  html.setAttribute("lang", lang);
  html.setAttribute("dir", lang === "he" ? "rtl" : "ltr");
})();
