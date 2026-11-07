import { describe, expect, it } from 'vitest';
import { adoptionBubbleLayout } from './adoptionBubbleLayout';

describe('disposição orgânica da adoção', () => {
  it('mantém círculos proporcionais sem sobreposição em larguras diferentes', () => {
    const items = [100, 97, 92, 83, 82, 81, 75, 71, 68, 66, 62].map((percent, index) =>
      ({ id: `DEP-${index}`, percent }));
    for (const width of [360, 700, 1000]) {
      const layout = adoptionBubbleLayout(items, width);
      expect(layout.bubbles).toHaveLength(items.length);
      expect(layout.bubbles[0].size).toBeGreaterThan(layout.bubbles.at(-1)!.size);
      if (width === 700) expect(layout.height).toBeLessThan(650);
      for (const bubble of layout.bubbles) {
        expect(bubble.x - bubble.size / 2).toBeGreaterThanOrEqual(0);
        expect(bubble.y - bubble.size / 2).toBeGreaterThanOrEqual(0);
        expect(bubble.x + bubble.size / 2).toBeLessThanOrEqual(layout.width);
        expect(bubble.y + bubble.size / 2).toBeLessThanOrEqual(layout.height);
        for (const other of layout.bubbles) {
          if (other === bubble) continue;
          expect(Math.hypot(bubble.x - other.x, bubble.y - other.y))
            .toBeGreaterThanOrEqual((bubble.size + other.size) / 2);
        }
      }
    }
  });
});
