# Privacy policy

[На русском](#политика-конфиденциальности)

Grafema collects no data. It has no access to the internet, no ads, no analytics and no accounts.

To do its job, it reads the list of apps on your device: their names, icons and shortcuts. The list stays on the device. Grafema remembers the names there so that the home screen opens faster. Widgets on the home screen show their content in Grafema, which neither reads nor stores it.

Notification dots are off until you give Grafema access to notifications in the system settings. With the access, it looks at which apps have notifications and marks their icons. It doesn't read what the notifications say and stores nothing about them. You can take the access back at any time.

A swipe down on the home screen opens the notifications of the system. The permission for it, `EXPAND_STATUS_BAR`, opens them and shows Grafema nothing of what is in them.

"Uninstall" in the menu of an app needs the permission `REQUEST_DELETE_PACKAGES`. It only lets Grafema ask the system to uninstall the app. The system then asks you, and nothing is uninstalled without your consent.

On phones that allow gestures only with their own home screen, Grafema has gestures of its own. They are off until you turn on "Grafema gestures" in the accessibility settings. This accessibility service feels touches at the edges of the screen and turns swipes into going back, going home and recent apps. Any other touch there it repeats for the app under it. It doesn't ask the system for what is on the screen or for what you type, and stores nothing. You can turn it off at any time.

The service learns which app opens in three cases only:

- You turn on "Switch apps along the bottom edge". It uses this to switch between them.
- You choose apps to open without the gestures. It uses this to keep the gestures out of them.
- The phone is locked. It uses this to tell the lock screen from an app over it, such as the camera, where the gestures work.

The recent apps stay in memory and are gone once Grafema stops.

If you set up Shizuku to hide the navigation buttons on such a phone, Grafema uses it only to hide the buttons and the line at the bottom or bring them back, and to turn its own gestures on: when you tap to do so, and again after an app you open without them. Shizuku asks you before it lets Grafema do so, and you can take this back in Shizuku. The permission for it is `moe.shizuku.manager.permission.API_V23`. Grafema also uses Shizuku once to give itself the permission `WRITE_SECURE_SETTINGS`, described below.

Grafema can do the same without Shizuku once you grant it `WRITE_SECURE_SETTINGS`, either with Shizuku or from a computer. It uses this permission for nothing else. To take it back, run `adb shell pm revoke io.github.monosans.grafema android.permission.WRITE_SECURE_SETTINGS`.

Android 15 and later can keep apps in a private space. Grafema comes with the permission to show it, `ACCESS_HIDDEN_PROFILES`, but does so only if you turn it on in the settings. The apps in it are listed only there while it is unlocked, and nothing about them is stored.

Your settings (the alphabet, the look, the apps and widgets on the home screen, the hidden apps, the names, letters and icons you gave them) are stored on the device. If backups are on in Android, the system adds the settings to your encrypted backup and moves them to a new device. Uninstalling Grafema deletes them from the device. You can also save the settings to a file of your choice.

If you choose a picture as an icon, the system shows you your pictures and hands Grafema only the one you pick. A small copy of it is kept with the settings. Grafema has no access to the rest.

The links to the source code, to the feedback form and to this page, "Check for updates" and the download of Shizuku open in your browser or an app store, which have their own privacy policies.

"Write an email" opens your mail app with the version of Grafema and Android and the model of your device already in the message. You see them before you send it and can delete them.

If Grafema crashes or freezes, it keeps a technical record of what it was doing on the device. The record can contain the name of an app. The next time the home screen opens, Grafema asks whether you want to write to the developer. Only if you agree, it opens your mail app with the record in the message. Grafema itself sends nothing. What the mail app does with the draft, such as saving it on a server, is up to its own privacy policy. The record is not part of backups.

Questions and requests: <hsyqixco@protonmail.com> or <https://github.com/monosans/grafema/issues>.

Last updated on December 28, 2026.

## Политика конфиденциальности

Графема не собирает никаких данных. У неё нет доступа в интернет, рекламы, аналитики и учётных записей.

Для работы она читает список приложений на устройстве: их названия, иконки и быстрые действия. Этот список не покидает устройство. Виджеты на главном экране показывают в Графеме своё содержимое, но она его не читает и не сохраняет.

Значки уведомлений выключены, пока вы не дадите Графеме доступ к уведомлениям в настройках системы. С ним она смотрит, у каких приложений есть уведомления, и отмечает их иконки. Содержимое уведомлений она не читает и ничего о них не сохраняет. Доступ можно забрать в любой момент.

Свайп вниз по главному экрану открывает уведомления системы. Для этого нужно разрешение `EXPAND_STATUS_BAR`. Оно только открывает их, содержимого Графема не видит.

Для пункта "Удалить приложение" в меню приложения нужно разрешение `REQUEST_DELETE_PACKAGES`. С ним Графема может только попросить об этом систему. Система спросит вас, и без вашего согласия ничего не удалится.

На телефонах, где жесты есть только с их собственным главным экраном, у Графемы есть свои. Они выключены, пока вы не включите "Жесты Графемы" в специальных возможностях. Эта служба специальных возможностей чувствует касания у краёв экрана и превращает свайпы в "Назад", "Домой" и недавние приложения. Остальные касания у края она повторяет для приложения под ней. Что на экране и что вы вводите, она у системы не запрашивает и ничего не сохраняет. Выключить её можно в любой момент.

Какое приложение открылось, служба узнаёт только в трёх случаях:

- Вы включили "Переключать приложения вдоль нижнего края". Так она переключает приложения.
- Вы выбрали приложения, которые открываются без жестов. Так жесты не мешают в них.
- Телефон заблокирован. Так она отличает экран блокировки от приложения поверх него, например камеры, где жесты работают.

Недавние приложения она держит в оперативной памяти, и они пропадают, когда Графема останавливается.

Если вы настроите Shizuku, чтобы убрать кнопки навигации на таком телефоне, Графема через него только убирает и возвращает кнопки и полоску внизу, а ещё включает свои жесты: когда вы сами об этом просите и после приложения, которое открываете без них. Перед этим Shizuku спросит вас, и там же разрешение можно забрать. Называется оно `moe.shizuku.manager.permission.API_V23`. Графема ещё один раз выдаёт себе через Shizuku разрешение `WRITE_SECURE_SETTINGS`, о нём ниже.

Графема умеет то же без Shizuku, если выдать ей `WRITE_SECURE_SETTINGS` через Shizuku или с компьютера. Ни для чего другого она это разрешение не использует. Забрать его можно командой `adb shell pm revoke io.github.monosans.grafema android.permission.WRITE_SECURE_SETTINGS`.

Android 15 и новее может держать приложения в частном пространстве. У Графемы есть разрешение его показывать, `ACCESS_HIDDEN_PROFILES`, но делает она это, только если вы включите его в настройках. Приложения из него видны только в нём самом и только пока оно разблокировано, и ничего о них не сохраняется.

Настройки (алфавит, внешний вид, приложения и виджеты на главном экране, скрытые приложения, названия, буквы и иконки, которые вы задали) хранятся на устройстве. Если в Android включено резервное копирование, система добавит их в вашу зашифрованную копию и перенесёт на новое устройство. При удалении Графемы они удаляются с устройства. Настройки можно также сохранить в файл там, где вы укажете.

Если вы выберете картинку для иконки, ваши картинки покажет система, а Графема получит только выбранную. Её уменьшенная копия хранится вместе с настройками. К остальным у Графемы доступа нет.

Ссылки на исходный код, форму обратной связи и эту страницу, "Проверить обновления" и загрузка Shizuku открываются в браузере или магазине приложений, у которых своя политика конфиденциальности.

"Написать письмо" открывает вашу почту, и в письме уже указаны версии Графемы и Android и модель устройства. Вы видите их до отправки и можете удалить.

Если Графема закрылась с ошибкой или зависла, она сохраняет на устройстве техническую запись о том, что делала. В записи может оказаться название приложения. Когда главный экран откроется снова, Графема спросит, хотите ли вы написать разработчику. Если вы согласитесь, откроется ваша почта с этой записью в письме. Сама Графема ничего не отправляет. Что почта делает с черновиком, например сохраняет ли его на сервере, зависит от её собственной политики конфиденциальности. В резервные копии запись не попадает.

Вопросы и обращения: <hsyqixco@protonmail.com> или <https://github.com/monosans/grafema/issues>.

Обновлено 28 декабря 2026 года.
