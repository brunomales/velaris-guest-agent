# Seed data – Hotel Velaris (fictional)

All people, bookings and prices are fictional. Emails use the reserved `example.com` domain.

| File | Content |
|---|---|
| `rooms.json` | 60 rooms on 4 floors (room 204 = 2nd floor) |
| `guests.json` | 40 fictional guests |
| `reservations.json` | 46 reservations |

## Relative dates

Reservations do not use fixed dates. `arrivalOffsetDays` is counted from the day the
application starts (0 = today, -1 = yesterday, 3 = in three days). Departure = arrival + `nights`.
This keeps the data "current" whenever the demo is run.

Statuses: `CONFIRMED`, `CHECKED_IN`, `CHECKED_OUT`, `CANCELLED`.

## Test scenarios built into the data

| Reservation | Guest | Scenario |
|---|---|---|
| R001 | Anna Müller, room 204 | Departs tomorrow; room is free tomorrow → late check-out possible (needs reception approval) |
| R002 / R003 | James Carter, room 205 / Sophie Laurent | Carter departs tomorrow, Laurent arrives in the same room → late check-out not possible |
| R004 / R005 | Olivia Smith 212 / Daniel Smith 306 | Same last name → identity check must use room number + last name |
| R006 | Ingrid Hansen, Velaris Suite 414 | VIP in-house guest → complaints always escalated |
| R007 | Hannah Weber, room 111 | Arrives today with a 6 kg dog → pet must be confirmed by reception |
| R008 | Marco Bianchi | Non-refundable rate → cannot be cancelled |
| R009 | Emma Johansson | Booked via booking website (OTA) → partner's cancellation rules |
| R010 | Liam O'Brien | Repeat guest |
| R011 | Ethan Brown, Family Suite 105 | Family with 2 children → baby cot / extra bed |
| R012 | Yuki Tanaka | Already checked out → no in-house services |
| R013 | Grace Murphy | Cancelled booking |
| R014 | Henry Clarke, Velaris Suite 415 | Future VIP arrival |
| R015 | Viktor Horvat, room 101 | Accessible room |

Reservations R016–R046 are random filler (generated with a fixed random seed, no overlapping stays).
