# Komunikaty – darmowe komunikaty na Androida wyświetlane nad wszystkimi aplikacjami

Projekt składa się z dwóch części:

- **Aplikacja na Androida** (`app/`) – działa w tle, odbiera komunikaty i wyświetla je jako okno nad wszystkimi aplikacjami. Ma przycisk „OK, przeczytałem”, który wysyła potwierdzenie.
- **Strona nadawcza** (`docs/index.html`) – służy do wysyłania komunikatów do wszystkich urządzeń, do grupy albo do jednego urządzenia. Pokazuje też listę urządzeń i potwierdzenia przeczytania.

Komunikaty przechodzą przez darmowy, publiczny serwer **ntfy.sh**. Nie potrzebujesz własnego serwera, Android Studio ani płatnych kont.

---

## Krok 1. Wgraj projekt na GitHuba (za darmo)

1. Załóż darmowe konto na https://github.com.
2. Utwórz nowe repozytorium **publiczne** (przycisk „New”), np. `komunikaty`.
3. Na stronie repozytorium wybierz **Add file → Upload files** i przeciągnij całą zawartość tego folderu (rozpakowanego ZIP-a), czyli foldery `app`, `docs`, `.github` i pozostałe pliki. Zatwierdź przyciskiem **Commit changes**.

> Folder `.github` jest ukryty. Na Macu pokażesz go skrótem **Cmd+Shift+.** w Finderze, a w Windowsie przez **Widok → Pokaż → Ukryte elementy**. Jeśli nie da się go wgrać, wejdź w zakładkę **Actions → set up a workflow yourself**, wklej zawartość pliku `.github/workflows/build.yml` i zatwierdź.

Repozytorium może być publiczne, bo nie ma w nim żadnych haseł ani kluczy. Klucz ustawiasz dopiero na stronie i w aplikacji.

## Krok 2. Pobierz gotową aplikację (APK)

1. W repozytorium wejdź w zakładkę **Actions**. Po wgraniu plików budowanie uruchomi się samo i potrwa około 3–5 minut.
2. Gdy przy zadaniu „Zbuduj APK” pojawi się zielony znaczek ✔, kliknij je i na dole strony, w sekcji **Artifacts**, pobierz **Komunikaty-APK** (plik ZIP z `app-debug.apk` w środku).

## Krok 3. Uruchom stronę nadawczą (GitHub Pages, za darmo)

1. W repozytorium otwórz **Settings → Pages**.
2. W polu **Source** wybierz **Deploy from a branch**, gałąź **main** i folder **/docs**, potem **Save**.
3. Po 1–2 minutach strona będzie dostępna pod adresem `https://TWOJA-NAZWA.github.io/komunikaty/`.
4. Na stronie otwórz **Ustawienia**, kliknij **Wygeneruj nowy klucz**, a potem **Zapisz**. Zapamiętaj klucz, bo wpiszesz go na telefonach.
5. **Skopiuj link dla nadawcy** zawiera już klucz. Wysyłasz go osobie, która ma nadawać komunikaty, a ona po prostu go otwiera.

## Krok 4. Zainstaluj aplikację na każdym telefonie

1. Przenieś plik `app-debug.apk` na telefon (mailem, kablem albo przez dysk w chmurze) i otwórz go.
2. Zezwól na instalację z nieznanych źródeł, gdy telefon o to poprosi. Jeśli pojawi się ostrzeżenie Play Protect, wybierz „Zainstaluj mimo to”.
3. W aplikacji **Komunikaty**:
   - wpisz **klucz** taki sam jak na stronie,
   - wpisz **nazwę urządzenia**, np. `kasa-1`, oraz opcjonalnie **grupę**, np. `magazyn`,
   - kliknij **Zezwól na wyświetlanie nad aplikacjami** i włącz przełącznik dla „Komunikaty”,
   - kliknij **Wyłącz optymalizację baterii** i potwierdź,
   - kliknij **Zezwól na powiadomienia** (Android 13 i nowsze),
   - kliknij **Zapisz i uruchom odbieranie**, a potem **Pokaż komunikat testowy**.

Po kilku sekundach urządzenie pojawi się na stronie w sekcji „Urządzenia”.

### Jeśli przełącznik „Wyświetlanie nad aplikacjami” jest wyszarzony

Na nowszych Androidach aplikacje spoza Sklepu Play mają czasem zablokowane niektóre ustawienia. Wejdź w **Ustawienia → Aplikacje → Komunikaty**, dotknij **⋮** (prawy górny róg), wybierz **Zezwól na ustawienia z ograniczeniami** i spróbuj ponownie.

### Xiaomi, Huawei, Oppo, Vivo, Realme, Samsung

Te telefony agresywnie zamykają aplikacje w tle. Dodatkowo:
- **Xiaomi:** Ustawienia → Aplikacje → Komunikaty → włącz **Autostart**, a w „Oszczędzanie baterii” wybierz **Bez ograniczeń**.
- **Samsung:** Ustawienia → Bateria → Limity użycia w tle → dodaj „Komunikaty” do **Aplikacji nigdy nieuśpionych**.
- **Huawei:** Ustawienia → Bateria → Uruchamianie aplikacji → Komunikaty → **Zarządzaj ręcznie** (zaznacz wszystko).
- Na wszystkich telefonach warto zablokować aplikację na liście ostatnich aplikacji (ikona kłódki).

Instrukcje dla konkretnych modeli znajdziesz na https://dontkillmyapp.com.

---

## Jak rozróżniane są urządzenia

Każde urządzenie odbiera komunikaty z trzech kanałów:

| Na stronie wybierasz | Kto dostaje komunikat |
|---|---|
| Wszystkie urządzenia | każdy telefon z tym samym kluczem |
| Grupa `magazyn` | telefony, które mają wpisaną grupę `magazyn` |
| Urządzenie `kasa-1` | tylko telefon o nazwie `kasa-1` |

Nazwy nie rozróżniają wielkości liter, a polskie znaki są zamieniane („Łódź 2” → `lodz-2`). Nadaj każdemu telefonowi inną nazwę.

## Ważne ograniczenia

- **Bezpieczeństwo:** klucz działa jak hasło. Każdy, kto zna klucz albo ma link, może wysyłać komunikaty i widzieć listę urządzeń. Nie wysyłaj danych poufnych, bo serwer ntfy.sh jest publiczny. Jeśli link wycieknie, wygeneruj nowy klucz i wpisz go na telefonach.
- **Telefon bez internetu:** komunikat czeka na serwerze około 12 godzin. Gdy telefon w tym czasie wróci do sieci, komunikat się pokaże. Po dłuższej przerwie przepadnie.
- **Limity ntfy.sh:** darmowy serwis ma dzienny limit liczby wiadomości z jednego adresu IP. Przy zwykłym użyciu (kilkadziesiąt komunikatów dziennie) nie ma to znaczenia.
- **Stała ikonka na pasku:** aplikacja musi stale utrzymywać połączenie, dlatego Android pokazuje jej powiadomienie „odbieranie włączone”. Można je zwinąć lub wyciszyć w ustawieniach powiadomień, ale nie da się go usunąć.
- **Ekran blokady:** gdy telefon jest zablokowany PIN-em lub wzorem, ekran się zaświeci, telefon zadzwoni i zawibruje, a okno będzie widoczne zaraz po odblokowaniu.

## Wysyłanie bez strony (opcjonalnie)

Komunikat można też wysłać z wiersza poleceń, np.:

```
curl -H "Title: Uwaga" -d "Treść komunikatu" https://ntfy.sh/TWOJ-KLUCZ-wszyscy
```

Do grupy użyj `TWOJ-KLUCZ-grupa-NAZWA`, a do jednego urządzenia `TWOJ-KLUCZ-urz-NAZWA`.

## Własny serwer (gdy kiedyś zechcesz)

ntfy to otwarte oprogramowanie, które można postawić u siebie (https://docs.ntfy.sh/install/). Wtedy w aplikacji i na stronie wystarczy zmienić adres serwera.
