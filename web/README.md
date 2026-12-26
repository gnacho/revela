# Web

<p align="center">
  <a href="README.es.md">Español</a> |
  <a href="README.md">English</a>
</p>

Source of the revela website. Plain HTML, CSS and JavaScript with no build step:
the folder is served as is.

- `index.html` holds the page in English, which is what search engines read.
- `styles.css` holds all the styles. There is no inline CSS or JavaScript, so the
  server can send a strict Content-Security-Policy.
- `i18n.js` has every text in English and Spanish under the same keys. `app.js`
  picks the language (`?lang=` in the URL, then the visitor's last choice, then
  the browser language, then English).
- `img/` holds renders made by revela's own engine on the sample photos:
  `expo_*` (exposure from 0 to 1.2 EV), `t_*` (tools), `lf_*` and `lb_*` (looks)
  and `capa_*` (the eight combinations of three layers: 1 exposure, 2 warm,
  4 vignette). `m_*` are library thumbnails.
- `qr.js` stores the look QR codes, generated with `LookCodec` and `Qr`.
- `revela-promo-*.mp4` is the video and `social-*.jpg` its poster, which is also
  the image shown when the link is shared.
- `fdroid-qr.svg` encodes the address and fingerprint of `fdroid.cloudless.club`,
  the repository of all the cloudless.club apps.
- The typeface is Familjen Grotesk, under the OFL (`familjen-OFL.txt`).
- Two cookieless counters run on the page: GoatCounter on
  `stats.revela.cloudless.club` and Umami on `stat.domatix.com`. Neither sets a
  cookie nor touches local storage, so the page needs no consent banner.

To try it locally:

```sh
python3 -m http.server -d web 8000
```

The address `revela.cloudless.club` appears in `index.html`, `robots.txt` and
`sitemap.xml`. When a text changes, change it in both languages in `i18n.js` and
keep the English in `index.html` in step. Bump the `?v=` of the scripts and the stylesheet in `index.html`
whenever one of them changes.
