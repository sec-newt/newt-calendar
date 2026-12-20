# Newt Calendar

A private Android app, part of the Newt family (built from
[newt-android-template](https://github.com/sec-newt/newt-android-template)).
It follows the [house style](NEWT_STYLE.md).

> **A personal project, in early development.**

## Install

Releases are built and signed by GitHub Actions. Install and update with
Obtainium from this repository's Releases page.

## Before you start

Newt Calendar has **no internet access**. It reads and writes the calendars
already on your phone. To see a calendar from a server (CalDAV, Nextcloud,
Radicale and others), install a sync app such as **DAVx⁵** and add your
account there first. Changes you make here go back to the server the next
time the sync app runs.

On first open, the app asks for two things:

- **Calendar access**, to show and save your events.
- **Notifications**, to show your reminders.

### Turn off Etar's notifications, or every reminder comes twice

If Etar (or another calendar app) is also installed, open it and turn its
notifications off in its settings. Android sends each
reminder to every calendar app, so with both on, each one shows up twice.

## The views

Tap **☰** (top left) to switch views, jump back to today, or open
**Settings**. The app opens on Month; to open on another view, pick it under
**Opens on** in Settings.

- **Month**: the month's name with **‹** and **›** beside it, then the
  **Next up** card (your next event and the one after it), then the grid.
  - Days with events sit on a shaded tile; the busier the day, the brighter
    the tile (1 event, 2 to 3, 4 or more). Free days have no tile.
  - A short bar under the date for each timed event, in its calendar's color.
  - A thick band for all-day events. An event that runs several days is one
    band joined across those days.
  - Tap a day to list its events under the grid. Swipe the grid or the title
    left or right, or tap **‹** / **›**, to change months.
- **Agenda**: every day from today, each day's events under its date. Days
  with nothing on are shown too, as a line like "Mon 21 Dec – Tue 22 Dec ·
  2 days free". Tap **Show more** at the bottom for the next two months.
- **Day**: one day's events. **‹** and **›** beside the date, or a swipe left
  or right, step a day; **☰ → Go to today** jumps back.

Tap any event to see all of it: when, which calendar, where, how it repeats,
reminders and notes, each on its own line with a small icon in front (TalkBack
names each one, as in "Where, Main St clinic"). Tap the floating **✏ Edit**
button to change it. **⋮** (top right) has **Duplicate**, which opens a new
event filled in from this one (a date of a repeating event is copied as a
single event), and **Delete**, which asks first. **←** goes
back. Calendars that can't be changed from the phone (contact birthdays,
subscribed feeds) have no Edit button and no Delete, but you can still
duplicate their events into a calendar you can change.

Every time is 24-hour (`19:00`). Weeks start on Sunday.

## Adding and changing events

Tap the **+** at the bottom right; the new event starts on the day you're
looking at. Fill in the title, pick a calendar (tap the calendar row to see
the list), and set the start and end. Changing the start moves the end with
it, so the event keeps its length. **Save** is at the top; **←** leaves
without saving. To remove a reminder, tap the 🗑 beside it. When changing an
event, **⋮** at the top has **Delete event**.

When you change or delete one date of a repeating event, the app asks how
far the change goes:

- **Only this one**: just that date.
- **This and following**: that date and every one after it. The earlier
  dates stay as they were.
- **All**: the whole series.

To drop a single date (a holiday, say), open that date, tap **Edit**, then
**⋮ → Skip … only**.

### Which calendar new events go in

New events start in the first calendar that can take them and is shown
(or, if none is shown, the first that can take them). To pick a different
one, open **Settings** (**☰** → **Settings**) and choose it under
**New events go in**. You can still change the calendar on each event before
saving.

## Adding events from other apps and websites

Newt Calendar can take events from other places. The first time, Android
asks which app to use: pick **Newt Calendar**, then **Always**, and it's
your default from then on.

- **"Add to calendar" in another app**: the new event opens already filled
  in. Check it and tap **Save**. Nothing is saved until you do.
- **A calendar file (.ics)** from a website, an email or Files: tap it, or
  share it to Newt Calendar.
  - One event opens filled in, the same as above.
  - Several events open a list. Pick the calendar and tap **Add … events**.
    At most 200 are added at once.
- The app keeps the title, place, notes, times, all day, how it repeats and
  reminders. It leaves out cancelled events and one-date changes to a
  series. Dates removed from a repeating event in the file come back, so
  skip them again here if needed.
- Times are shown in your phone's time zone. A repeating event from another
  time zone keeps repeating at its own local time there, so it still lines up
  when only one of the places changes its clocks. Changing its title or
  times here keeps that; changing how it repeats moves it to your phone's
  zone. A time zone the app doesn't
  know (some Windows programs write their own names) is read as your phone's.
- **Subscribing to a calendar** (a `webcal://` link) needs the internet, so
  it isn't done here. Add the link to **ICSx⁵** (from the makers of DAVx⁵)
  and the calendar shows up here.

## Repeating events

Pick **Daily**, **Weekly**, **Monthly** or **Yearly**, then set how often
with **−** and **+**. Under the choices, a sentence reads the rule back to
you, with the next five dates, so you can check it before saving.

**Example: the 5th Wednesday of every month.** Pick **Monthly**, then
**On the…**, then **5th** and **Wed**. The readback says:

> 5th Wednesday of every month: 30 Dec, 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec

Months without a 5th Wednesday are skipped, and the note under the choices
says so. Pick **Last** instead of **5th** to get one every month.

**Until** sets when it stops: never, on a date, or after a number of times.

A rule made in another app that the builder can't show is kept exactly as it
is. The event says "Custom rule made in another app"; tap **Replace this
rule** only if you want to make a new one.

## Colors

Each calendar keeps its own color, and every event names its calendar, so
color is never the only clue.

In **Settings** (**☰** → **Settings**):

- **Match the theme** (the default) swaps each calendar's color for the
  nearest one in the theme you're using, Black ICE or Tokyo Night.
- **Original colors** uses the colors from the calendar itself.
- Under each calendar, tap a color to pick it yourself. The last circle is
  the calendar's original color. **Reset** goes back to automatic.

Picks are kept on this phone only. They never change the calendar on the
server, so someone else sharing the calendar keeps their own colors.

## Opening from Newt Home

Tapping an event or the date on Newt Home opens it here. No setup is needed.
