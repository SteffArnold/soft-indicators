package com.softindicators;

import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure geometry for linked tiles, no RuneLite dependencies (testable on its own).
 *
 * 1. Union of the tile squares -> outer outline (and holes).
 * 2. Every corner moves inwards by the inset.
 * 3. Outer corners get the single-tile radius, inner corners a small radius.
 *
 * Result: loops of points in local units, relative to the south-west corner of the reference tile.
 */
final class GroupGeometry
{
	private GroupGeometry()
	{
	}

	/**
	 * @param cells      tile coordinates (x, y), y = north
	 * @param refX       x of the reference tile
	 * @param refY       y of the reference tile
	 * @param tile       local units per tile (128)
	 * @param inset      gap to the tile edge
	 * @param convexR    radius of outer corners (single-tile radius)
	 * @param concaveR   radius of inner corners
	 * @param exponent   superellipse exponent (2 = circle)
	 * @param steps      points per corner arc
	 */
	static List<List<double[]>> build(List<int[]> cells, int refX, int refY, int tile,
		double inset, double convexR, double concaveR, double exponent, int steps)
	{
		Area area = new Area();
		for (int[] c : cells)
		{
			area.add(new Area(new Rectangle(c[0], c[1], 1, 1)));
		}
		List<List<int[]>> loops = outlineLoops(area);
		List<List<double[]>> result = new ArrayList<>();
		if (loops.isEmpty())
		{
			return result;
		}

		// The loop with the largest area is an outer outline; its winding tells where "inside" is.
		// Holes wind the opposite way, so "inside is on the left/right" holds for every loop.
		List<int[]> biggest = loops.get(0);
		for (List<int[]> l : loops)
		{
			if (Math.abs(signedArea(l)) > Math.abs(signedArea(biggest)))
			{
				biggest = l;
			}
		}
		final boolean insideLeft = signedArea(biggest) > 0;
		final double e = 2.0 / exponent;

		for (List<int[]> loop : loops)
		{
			List<double[]> pts = new ArrayList<>();
			final int n = loop.size();
			for (int i = 0; i < n; i++)
			{
				int[] prev = loop.get((i - 1 + n) % n);
				int[] v = loop.get(i);
				int[] next = loop.get((i + 1) % n);
				int d1x = Integer.signum(v[0] - prev[0]);
				int d1y = Integer.signum(v[1] - prev[1]);
				int d2x = Integer.signum(next[0] - v[0]);
				int d2y = Integer.signum(next[1] - v[1]);

				boolean leftTurn = d1x * d2y - d1y * d2x > 0;
				boolean convex = leftTurn == insideLeft;
				double r = convex ? convexR : concaveR;

				// Inward normals of both edges; the corner moves inwards along both
				double n1x = insideLeft ? -d1y : d1y;
				double n1y = insideLeft ? d1x : -d1x;
				double n2x = insideLeft ? -d2y : d2y;
				double n2y = insideLeft ? d2x : -d2x;
				double vx = (v[0] - refX) * (double) tile + inset * (n1x + n2x);
				double vy = (v[1] - refY) * (double) tile + inset * (n1y + n2y);

				// Arc from (V - d1*r) to (V + d2*r), bulging towards V
				double cx = vx - d1x * r + d2x * r;
				double cy = vy - d1y * r + d2y * r;
				for (int j = 0; j <= steps; j++)
				{
					double t = Math.PI / 2 * j / steps;
					double fx = Math.pow(Math.cos(t), e);
					double fy = Math.pow(Math.sin(t), e);
					pts.add(new double[]{
						cx - d2x * r * fx + d1x * r * fy,
						cy - d2y * r * fx + d1y * r * fy});
				}
			}
			result.add(pts);
		}
		return result;
	}

	/** Corner points of each closed outline, without points on straight edges. */
	static List<List<int[]>> outlineLoops(Area area)
	{
		List<List<int[]>> loops = new ArrayList<>();
		List<int[]> cur = null;
		double[] c = new double[6];
		for (PathIterator it = area.getPathIterator(null); !it.isDone(); it.next())
		{
			int type = it.currentSegment(c);
			if (type == PathIterator.SEG_MOVETO)
			{
				cur = new ArrayList<>();
				cur.add(new int[]{(int) Math.round(c[0]), (int) Math.round(c[1])});
			}
			else if (type == PathIterator.SEG_LINETO && cur != null)
			{
				cur.add(new int[]{(int) Math.round(c[0]), (int) Math.round(c[1])});
			}
			else if (type == PathIterator.SEG_CLOSE && cur != null)
			{
				List<int[]> clean = removeStraightPoints(cur);
				if (clean.size() >= 4)
				{
					loops.add(clean);
				}
				cur = null;
			}
		}
		return loops;
	}

	private static List<int[]> removeStraightPoints(List<int[]> pts)
	{
		List<int[]> list = new ArrayList<>();
		for (int[] p : pts)
		{
			if (list.isEmpty() || list.get(list.size() - 1)[0] != p[0] || list.get(list.size() - 1)[1] != p[1])
			{
				list.add(p);
			}
		}
		if (list.size() > 1 && list.get(0)[0] == list.get(list.size() - 1)[0] && list.get(0)[1] == list.get(list.size() - 1)[1])
		{
			list.remove(list.size() - 1);
		}
		boolean removed = true;
		while (removed && list.size() > 3)
		{
			removed = false;
			for (int i = 0; i < list.size(); i++)
			{
				int[] a = list.get((i - 1 + list.size()) % list.size());
				int[] b = list.get(i);
				int[] d = list.get((i + 1) % list.size());
				long cross = (long) (b[0] - a[0]) * (d[1] - b[1]) - (long) (b[1] - a[1]) * (d[0] - b[0]);
				if (cross == 0)
				{
					list.remove(i);
					removed = true;
					break;
				}
			}
		}
		return list;
	}

	static double signedArea(List<int[]> l)
	{
		double s = 0;
		for (int i = 0; i < l.size(); i++)
		{
			int[] a = l.get(i);
			int[] b = l.get((i + 1) % l.size());
			s += (double) a[0] * b[1] - (double) b[0] * a[1];
		}
		return s / 2;
	}
}
