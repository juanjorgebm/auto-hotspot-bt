# Control BT

Convierte un teléfono Android (9 o más nuevo) en un **control Bluetooth** para Chromecast con Google TV, Android TV, PC, etc. Un solo dispositivo Bluetooth HID que es a la vez:

- **Control remoto de TV**: cruceta + OK, Atrás, Inicio, Menú, volumen, silencio, multimedia, canales, búsqueda.
- **Teclado**: lo que escribes en el teléfono se teclea en la TV; teclas especiales, F1–F12 y modificadores.
- **Mouse / touchpad**: mover, clic, clic derecho, desplazar con dos dedos.
- **Gamepad**: dos palancas, cruceta, A/B/X/Y, L1/R1/L2/R2, L3/R3, Select/Start/Home.

Usa `BluetoothHidDevice` (Android 9+). El APK se compila con GitHub Actions (`.github/workflows/build-controlbt.yml`) y se publica en la release `controlbt-latest`.
