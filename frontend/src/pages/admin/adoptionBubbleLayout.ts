export interface BubbleInput { id: string; percent: number | null }
export interface BubblePosition { id: string; percent: number | null; size: number; x: number; y: number }

/** Empacota círculos sem sobreposição; a área disponível cresce conforme a quantidade. */
export function adoptionBubbleLayout(items: BubbleInput[], availableWidth: number) {
  const width = Math.max(300, Math.floor(availableWidth));
  const smallest = Math.min(52, width * 0.19);
  const largest = Math.min(158, width * 0.45);
  const bubbles = [...items].sort((a, b) => (b.percent ?? -1) - (a.percent ?? -1))
    .map((item) => ({ ...item, size: smallest + (largest - smallest) * (item.percent ?? 0) / 100 }));
  const occupiedArea = bubbles.reduce((sum, item) => sum + Math.PI * (item.size / 2) ** 2, 0);
  const initialHeight = Math.max(260, Math.ceil(occupiedArea / (width * 0.58)));
  const gap = 6;

  for (let height = initialHeight; height <= Math.max(3600, initialHeight + 1600); height += 80) {
    const placed: BubblePosition[] = [];
    let fits = true;
    for (const item of bubbles) {
      const radius = item.size / 2;
      let position: BubblePosition | null = null;
      for (let step = 0; step < 12000; step++) {
        const distance = Math.sqrt(step) * 8;
        const angle = step * 2.399963229728653;
        const x = width / 2 + Math.cos(angle) * distance;
        const y = height / 2 + Math.sin(angle) * distance;
        if (x - radius < 4 || x + radius > width - 4 || y - radius < 4 || y + radius > height - 4) continue;
        if (placed.some((other) => Math.hypot(other.x - x, other.y - y) < (other.size + item.size) / 2 + gap)) continue;
        position = { ...item, x, y };
        break;
      }
      if (!position) { fits = false; break; }
      placed.push(position);
    }
    if (fits) return { width, height, bubbles: placed };
  }

  // Em telas extremamente estreitas ou com muitas áreas, mantém todos visíveis.
  const fallback = bubbles.map((item, index) => ({ ...item, x: width / 2,
    y: 8 + item.size / 2 + bubbles.slice(0, index).reduce((sum, previous) => sum + previous.size + gap, 0) }));
  return { width, height: fallback.length ? fallback.at(-1)!.y + fallback.at(-1)!.size / 2 + 8 : 0, bubbles: fallback };
}
