# Web

<p align="center">
  <a href="README.es.md">Español</a> |
  <a href="README.md">English</a>
</p>

Código de la web de revela. HTML, CSS y JavaScript sin más, sin paso de
compilación: la carpeta se sirve tal cual.

- `index.html` contiene la página en inglés, que es lo que leen los buscadores.
- `styles.css` tiene todos los estilos. No hay CSS ni JavaScript en línea, así que
  el servidor puede mandar una Content-Security-Policy estricta.
- `i18n.js` tiene todos los textos en inglés y en español bajo las mismas
  claves. `app.js` elige el idioma (`?lang=` en la URL, luego la última elección
  del visitante, luego el idioma del navegador y, si no, inglés).
- `img/` son renders del propio motor de revela sobre las fotos de ejemplo:
  `expo_*` (exposición de 0 a 1,2 EV), `t_*` (herramientas), `lf_*` y `lb_*`
  (estilos) y `capa_*` (las ocho combinaciones de tres capas: 1 exposición,
  2 cálido, 4 viñeta). `m_*` son miniaturas de la biblioteca.
- `qr.js` guarda los códigos QR de estilo, generados con `LookCodec` y `Qr`.
- `revela-promo-*.mp4` es el vídeo y `social-*.jpg` su cartel, que también es la
  imagen que se ve al compartir el enlace.
- `fdroid-qr.svg` codifica la dirección y la huella de `fdroid.cloudless.club`,
  el repositorio de todas las apps de cloudless.club.
- La letra es Familjen Grotesk, con licencia OFL (`familjen-OFL.txt`).
- En la página corren dos contadores sin cookies: GoatCounter en
  `stats.revela.cloudless.club` y Umami en `stat.domatix.com`. Ninguno pone
  cookies ni toca el almacenamiento local, así que la página no necesita
  banner de consentimiento.

Para probarla en local:

```sh
python3 -m http.server -d web 8000
```

La dirección `revela.cloudless.club` está en `index.html`, `robots.txt` y
`sitemap.xml`. Cuando cambie un texto, cámbialo en los dos idiomas en `i18n.js`
y mantén al día el inglés de `index.html`. Sube el `?v=` de los scripts y de la hoja de estilos en
`index.html` cada vez que cambie alguno.
