Qalaa Craft على لينكس (Nobara / Fedora)

=== للاعب (Prism Launcher) ===
  chmod +x install-qalaacraft.sh
  ./install-qalaacraft.sh عنوان-السيرفر
مثال لو السيرفر على نفس جهازك:  ./install-qalaacraft.sh localhost
بعدها افتح Prism، تلقى نسخة "Qalaa Craft" جاهزة. اضغط Launch.
(أول تشغيل Prism بينزل فورج والجافا بنفسه)

=== السيرفر ===
  mkdir ~/qalaa-server && cp setup-server.sh ~/qalaa-server/ && cd ~/qalaa-server
  ./setup-server.sh
  ./start.sh
في شاشة السيرفر اكتب:  op اسمك
بعدها في اللعبة اضغط K لفتح لوحة الراوي.

لو بيدخلون من أجهزة ثانية افتح البورت:
  sudo firewall-cmd --add-port=25565/tcp --permanent && sudo firewall-cmd --reload
