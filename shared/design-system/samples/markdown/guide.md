# Walking the harbour wall

The wall runs from the ferry steps to the light, **2.9 km** there and back. It is flat, *mostly* dry, and open
all year.
Start before nine and you will have it ***nearly* to yourself**.

## Before you go

- Shoes with a good grip
- A windproof layer, **even in June**
- The [tide table](https://example.com/tides) for the day
- Your key code, which looks like `HW-2047`

> The last stretch is under water for an hour either side of a spring tide.
> If the red lamp is lit, turn back.

### On the way

1. Take the steps down beside the ferry office.
2. Keep to the *inner* side as far as the second bench, where the path narrows and the handrail begins.
3. At the light, ring the bell. It is expected.

![The light at the end of the wall](https://example.com/light.jpg)

## Times and distances

| Part | Distance | Time | Surface |
| --- | --- | --- | --- |
| Ferry steps to the first bench | 0.6 km | 8 min | Paved |
| First bench to the light | 0.9 km | 12 min | Stone, *uneven* |
| Back along the market | 1.4 km | 15 min | Paved |

---

#### Load it on your watch

Send the route from a terminal, or change the file yourself:

```sh
trail export harbour-wall --format gpx --with-stops --to watch
trail sync
```

```diff
 stops:
-  - Fish market
+  - Corner bakery
   - Harbour light
```

More walks like this one are at https://example.com/walks.  
Anything else, such as <b>raw HTML</b> or ~~struck out~~ text, is shown as it was typed.
