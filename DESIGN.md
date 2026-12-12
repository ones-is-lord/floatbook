# Notebook design

FloatBook looks like an inverted composition book: a black page, white ink, ruled lines,
a coloured margin and binder holes. The visual rules below keep it consistent.

## Palette

| Token | Value | Use |
| --- | --- | --- |
| `BLACK_PAGE` | `#000000` | Page background (OLED black) |
| `SURFACE` | `#0A0A0D` | Cards, rails, header bands |
| `SURFACE_ELEVATED` | `#121318` | Chips, inputs |
| `BORDER_SUBTLE` | `#2A2E37` | Card and chip outlines |
| `RULE_LINE` | `#2A303B` | Horizontal rules (faint but visible on black) |
| `INK_WHITE` | `#FFFFFF` | Body text |
| `INK_SECONDARY` | `#D0D6E0` | Supporting text |
| `INK_MUTED` | `#7D8696` | Hints, labels |

Accents: cyan `#00E5FF` (default), crimson `#FF453A`, amber `#FFD60A`, white,
green `#32D74B`, violet `#BF5AF2`, orange `#FF9F0A`, mint `#66D9C8`, blue `#0A84FF`.
The accent drives the margin rule, active tab, section titles and primary buttons.

## The page

- **Top margin.** The app wordmark is written in a large handwritten face (Caveat) in
  the page's top margin, indented past the margin rule. No tagline or subtitle.
- **First rule is the title.** The title editor is transparent and sits on the first
  rule; body text starts on the next rule with identical pitch.
- **Left margin.** Section tabs (PAD, SAVED, CLIPS, DEV, SETUP) stack vertically in the
  left margin like index tabs; the page starts to their right.
- **Margin rule.** A 1.5 px line in the accent colour, about 26 dp from the page edge.
- **Punch holes.** Subtle dark dots every third rule on list pages and the pad.

## Components

- **Chips** — rounded rectangles (6–7 dp radius), 1 dp outline, bold 10–12 sp labels.
  Active state fills with the accent and uses black text.
- **Cards** — `SURFACE` fill, `BORDER_SUBTLE` outline, 10 dp radius, 13 dp padding.
- **Section titles** — monospace bold 11 sp, accent colour, all caps.
- **Type scale** — wordmark 42 sp handwritten; page body 12–22 sp user choice;
  card body 13 sp; muted notes 11–12 sp; labels 10 sp monospace.

## Overlay

The floating panel uses the same rules, colours and typography at a compact scale
(22 dp margin, 28 dp line pitch). It carries a drag header with the handwritten
wordmark, PASTE, trigger switch (EDGE/BUBBLE), APP and collapse controls.

## Accessibility and contrast

- White on pure black exceeds WCAG AAA for body text.
- Rules are deliberately dim (`#2A303B`) so they never compete with the writing.
- Buttons keep ≥ 36 dp touch height; chips ≥ 32 dp.
- Status is never colour-only: the active tab is filled, the floating tile changes
  background and text colour, and pinned pages change their star and label.
