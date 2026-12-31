# Мій день · Мой день · My Day

**Українська** · [Русский](#русский) · [English](#english)

Простий застосунок для людей, яким важко пам'ятати, який сьогодні день і чи випито таблетки, та для їхніх близьких. Безкоштовно, без реклами й реєстрації, працює без інтернету; усі записи лишаються в телефоні.

**Це не медичний виріб.** Застосунок пам'ятає лише те, що відмічено, і не знає, чи таблетки справді випито. Призначення, час і пропущені прийоми обговорюйте з лікарем.

## Що вміє (версія 7)
- **Головний екран**: день тижня, дата, частина доби й час; що вже зроблено і що далі.
- **💊 Таблетки**: велика підказка, яку комірку таблетниці відкрити; одна кнопка «випито». Повторний прийом: застосунок покаже, о котрій таблетки вже випито.
- **Немає відмітки** — застосунок не каже ні «пийте», ні «пропустіть», а просить подивитися в таблетницю: порожньо чи таблетки лежать. Якщо час минув — «поки не пийте, запитайте близьких» і записка зі слів лікаря.
- **Розклад для кожного дня тижня окремо**, будь-яка кількість прийомів; таблетниця, коробочки або своє фото.
- **🔔 Як нагадувати**: великий текст є завжди; картинка, мелодія, голос телефона, голос близького, вібрація, спалах — у будь-якому поєднанні.
- **➕ Відмітити**: їжа, прогулянка, світло, праска, вікно, двері та свої справи. Під кожною видно, коли це відмічено востаннє; фото — за бажанням. Списки «Перед сном» і «Перед виходом» або свої.
- **👜 Взяти з собою**: гаманець, ключі та інше — на початку списку «Перед виходом», одне натискання на все.
- **🔔 Сигнал перед справою**: наприклад, за годину до лікаря, разом із речами для неї.
- **❤️ Вимірювання**: нагадування про артеріальний тиск, введення по одному числу або фото тонометра, історія з графіком, надсилання й друк для лікаря. Застосунок числа не оцінює; межі й записку зі слів лікаря вписує близька людина.
- **📒 Що було сьогодні**: усі записи й плани на день.
- **📞 Близькі**: дзвінок одним дотиком, фото таблетниці, підсумок тижня.
- **🚀 Налаштування по кроках** під час першого запуску (повторити — в ⚙️), **🎓 навчання** на екранах, **💾 копія даних** у файл і відновлення.
- **⚙️ Налаштування** відкриваються утриманням 3 секунди, щоб не збити випадково.

## Нагадування: сайт чи Android-застосунок
Сайт може нагадати, лише поки його відкрито. **Для нагадувань потрібен Android-застосунок (APK)**: сигнал спрацьовує, коли застосунок закрито й екран заблоковано. Після встановлення відкрийте ⚙️ → «Перевірити нагадування». Деякі телефони обмежують фонові застосунки — перші дні тримайте й звичне нагадування.

APK: https://github.com/bispalov/MyDay/releases/latest/download/MyDay.apk (QR-код — [apk-qr.png](apk-qr.png)). Потрібен Android 8 або новіший.

## Для розробника
| Файл | Що це |
|---|---|
| `index.html` | увесь застосунок (`APP_VERSION`) |
| `texts.js`, `help.js` | тексти й довідка трьома мовами |
| `sw.js`, `manifest.json` | робота без інтернету, значок |
| `app/` | Android (Capacitor 9): `Plan.java` — коли сигналити, `Reminders.java` — системний будильник, `AlertService.java` — звук, голос, вібрація |
| `tests/` | `run.js` — сайт, `native-test.js` — міст Android із заглушкою, `android-e2e.*` — APK в емуляторі |

Реліз: див. [CLAUDE.md](CLAUDE.md), «Новая версия».

---
## Русский
Простое приложение для людей, которым трудно помнить, какой сегодня день и выпиты ли таблетки, и для их близких. Бесплатно, без рекламы и регистрации, работает без интернета; все записи остаются в телефоне.

**Это не медицинское изделие.** Приложение помнит только то, что отмечено, и не знает, выпиты ли таблетки на самом деле. Назначения, время и пропущенные приёмы обсуждайте с врачом.

Версия 7: день, дата и время крупно; какую ячейку таблетницы открыть и одна кнопка «выпито»; защита от повторного приёма; если отметки нет — просьба посмотреть в таблетницу; своё расписание на каждый день недели; напоминание в любом сочетании (текст, картинка, мелодия, голос телефона или близкого, вибрация, вспышка); отметки дел и проверок (свет, утюг, дверь) со временем и фото, списки «Перед сном» и «Перед выходом»; «Взять с собой» одним нажатием и сигнал перед делом дня; измерение давления с напоминанием, историей, графиком и печатью для врача (числа не оцениваются); записи и планы дня; звонок близким, фото таблетницы, итог недели; настройка и обучение по шагам; копия данных в файл и восстановление.

Сайт напоминает, только пока он открыт. Для напоминаний нужен Android (8 и новее): [MyDay.apk](https://github.com/bispalov/MyDay/releases/latest/download/MyDay.apk). После установки откройте ⚙️ → «Проверить напоминания»; первые дни держите и привычное напоминание.

## English
A simple app for people who find it hard to remember what day it is and whether they have taken their pills, and for those close to them. Free, no ads, no sign-up, works offline; all records stay on the phone.

**This is not a medical device.** The app only remembers what has been marked and cannot know whether pills were really taken. Discuss prescriptions, times and missed doses with a doctor.

Version 7: day, date and time in large type; which pillbox cell to open and a single “taken” button; protection against a second dose; when there is no mark, it asks to look in the pillbox; a separate schedule for each weekday; reminders in any combination (text, picture, melody, phone voice or a relative's voice, vibration, flash); marking activities and checks (light, iron, door) with time and photo, “Before bed” and “Before going out” lists; “Take with you” with one tap and a signal before a daily plan; blood pressure with reminders, history, a chart and a printout for the doctor (the numbers are not judged); day log and plans; calling relatives, pillbox photo, weekly summary; step-by-step setup and tutorial; data backup to a file and restore.

The website can only remind while it is open. Reminders need the Android app (8 or newer): [MyDay.apk](https://github.com/bispalov/MyDay/releases/latest/download/MyDay.apk). After installing, open ⚙️ → “Check reminders”, and keep your usual reminder for the first days.

## Автор / Author
👤 [@bispalov](https://github.com/bispalov) · Ліцензія MIT / MIT licence. Код написав ІІ-асистент Claude (Anthropic) за завданням і під керівництвом автора. / The code was written by the AI assistant Claude (Anthropic) on the author’s request and under the author’s guidance.
