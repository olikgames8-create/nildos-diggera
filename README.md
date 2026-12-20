# ArcadiaHunters 1.0.0

Fanowski plugin inspirowany serialem **Łowcy Trolli: Opowieści z Arkadii**.

## Wymagania

- Paper 1.21.11 (nie Fabric)
- Java 21
- Maven do zbudowania pliku JAR

## Funkcje w tej wersji

- Amulet Światła: PPM włącza/wyłącza przemianę w Łowcę Trolli.
- Zbroja Łowcy Trolli: podczas przemiany zakłada specjalnie nazwany zestaw zbroi i zapamiętuje poprzednią zbroję gracza.
- Menu Triumbriczne: Shift+PPM amuletem otwiera GUI. Kliknięcie kamienia zużywa go i na stałe osadza go w amulecie gracza.
- Trzy kamienie i moce:
  - Heartstone: regeneracja i dodatkowa osłona.
  - Oko Gunmara: noktowizja i większa szybkość.
  - Kamień Killahead: odporność na ogień i wyższy skok.
- Kraina Cieni: osobny, osobno zapisywany świat Minecraft.
- Most Killahead: `/toa bridge` buduje bramę w aktualnym świecie i w Krainie Cieni. Wejście w portal przenosi pomiędzy światami.
- Gunmar: `/toa spawn gunmar` przywołuje bossa (Ravager z dużą ilością zdrowia). Po pokonaniu upuszcza Oko Gunmara i Kamień Killahead.
- Gobliny: `/toa spawn goblin` albo `/toa goblins 5`. Gobliny mają 12% szansy na upuszczenie Heartstone.
- `/toa untransform` przywraca poprzednią zbroję, a `/toa transform` uruchamia przemianę.

W tej wersji nie ma bojowego młota ani bojowego berła. Nie dodano tych dwóch przedmiotów jako broni.

## Komendy

| Komenda | Działanie |
|---|---|
| `/toa help` | Pomoc |
| `/toa give amulet [gracz]` | Daje Amulet Światła |
| `/toa give heartstone [gracz]` | Daje Heartstone |
| `/toa give eye [gracz]` | Daje Oko Gunmara |
| `/toa give killahead [gracz]` | Daje Kamień Killahead |
| `/toa transform` | Włącza przemianę |
| `/toa untransform` | Wyłącza przemianę i przywraca poprzednią zbroję |
| `/toa bridge` | Buduje Most Killahead i portale |
| `/toa shadow` | Teleportuje administratora do Krainy Cieni (testowo) |
| `/toa spawn gunmar` | Przywołuje Gunmara |
| `/toa spawn goblin` | Przywołuje goblina |
| `/toa goblins [1-20]` | Przywołuje grupę goblinów |
| `/toa reload` | Odświeża zapisane linki portali |

Komendy administracyjne wymagają uprawnienia `arcadiahunters.admin` (domyślnie OP). Gracze mogą używać amuletu bez uprawnień administratora.

## Budowanie JAR

1. Zainstaluj JDK 21 i Apache Maven.
2. Otwórz folder `ArcadiaHunters` w IntelliJ IDEA jako projekt Maven albo uruchom w terminalu w tym folderze:

   ```bash
   mvn -U clean package
   ```

3. Gotowy plik znajdziesz w `target/ArcadiaHunters-1.0.0.jar`.
4. Wgraj JAR do folderu `plugins` serwera Paper 1.21.11 i zrestartuj serwer.

## Ważne informacje

- Most budowany jest w miejscu, w którym administrator wykona `/toa bridge`; w aktualnym świecie może zastąpić bloki w obszarze budowy. Najpierw wykonaj kopię zapasową i wybierz wolne miejsce.
- Kraina Cieni to osobny świat z normalnym generatorem Minecrafta, przyciemnioną pogodą i własnym mostem. To nie jest nowy typ wymiaru z własnymi biomami.
- Zbroja poprzedniego gracza jest przywracana po wyłączeniu przemiany, wyjściu z serwera i śmierci/odrodzeniu. W przypadku nagłego crasha serwera kopia zbroi przechowywana w pamięci może nie zostać odtworzona.
- To wersja 1.0.0: funkcje są proste i nie wymagają dodatkowych pluginów.
