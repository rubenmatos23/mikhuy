// Builds the bundled world map from Natural Earth 1:110m Admin 0 countries (public domain).
//
// Usage:
//   node tools/map/build-world-map.mjs <ne_110m_admin_0_countries.geojson> [output]
//
// Source: https://github.com/nvkelso/natural-earth-vector/blob/master/geojson/ne_110m_admin_0_countries.geojson
// Default output: shared/src/commonMain/composeResources/files/world_110m.txt
//
// Steps: drop Antarctica, project with the Natural Earth projection, scale to a 10000-unit-wide
// integer grid (y down), simplify each ring (Douglas–Peucker) and drop rings that become tiny.
//
// Output format (text, one record per line):
//   W <width> <height>                       world size in grid units
//   P <minX> <maxY> <scale>                  projection: gridX = (x - minX) * scale, gridY = (maxY - y) * scale
//   C <ADM0_A3>|<NAME>|<CONTINENT>           starts a country
//   R x,y x,y x,y ...                        one closed ring of the current country (absolute ints)
// Rings of one country are drawn and hit-tested with the even-odd rule, so holes (e.g. Lesotho
// inside South Africa) work without extra markers.

import { readFileSync, writeFileSync } from "node:fs";

const [input, output = "shared/src/commonMain/composeResources/files/world_110m.txt"] = process.argv.slice(2);
if (!input) {
  console.error("Usage: node tools/map/build-world-map.mjs <ne_110m_admin_0_countries.geojson> [output]");
  process.exit(1);
}

const GRID_WIDTH = 10000;
const SIMPLIFY_TOLERANCE = 3; // grid units (world is 10000 wide)
const MIN_RING_AREA = 40; // grid units²; drops specks that would be invisible
const EXCLUDE = new Set(["ATA"]); // Antarctica: wastes space in a landscape layout

// Natural Earth projection (Šavrič et al.), same formula as d3-geo-projection's geoNaturalEarth1.
function project(lonDeg, latDeg) {
  const lambda = (lonDeg * Math.PI) / 180;
  const phi = (latDeg * Math.PI) / 180;
  const phi2 = phi * phi;
  const phi4 = phi2 * phi2;
  return [
    lambda * (0.8707 - 0.131979 * phi2 + phi4 * (-0.013791 + phi4 * (0.003971 * phi2 - 0.001529 * phi4))),
    phi * (1.007226 + phi2 * (0.015085 + phi4 * (-0.044475 + 0.028874 * phi2 - 0.005916 * phi4))),
  ];
}

function perpendicularDistance(p, a, b) {
  const dx = b[0] - a[0];
  const dy = b[1] - a[1];
  const len2 = dx * dx + dy * dy;
  if (len2 === 0) return Math.hypot(p[0] - a[0], p[1] - a[1]);
  const t = Math.max(0, Math.min(1, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / len2));
  return Math.hypot(p[0] - (a[0] + t * dx), p[1] - (a[1] + t * dy));
}

function douglasPeucker(points, tolerance) {
  if (points.length <= 3) return points;
  const keep = new Uint8Array(points.length);
  keep[0] = keep[points.length - 1] = 1;
  const stack = [[0, points.length - 1]];
  while (stack.length) {
    const [start, end] = stack.pop();
    let maxDist = 0;
    let index = -1;
    for (let i = start + 1; i < end; i++) {
      const d = perpendicularDistance(points[i], points[start], points[end]);
      if (d > maxDist) {
        maxDist = d;
        index = i;
      }
    }
    if (index !== -1 && maxDist > tolerance) {
      keep[index] = 1;
      stack.push([start, index], [index, end]);
    }
  }
  return points.filter((_, i) => keep[i]);
}

function ringArea(points) {
  let area = 0;
  for (let i = 0, j = points.length - 1; i < points.length; j = i++) {
    area += (points[j][0] + points[i][0]) * (points[j][1] - points[i][1]);
  }
  return Math.abs(area / 2);
}

const geo = JSON.parse(readFileSync(input, "utf8"));

// Projected bounds of everything we keep, to place the world on the grid.
const features = geo.features.filter((f) => !EXCLUDE.has(f.properties.ADM0_A3));
let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
const projected = features.map((f) => {
  const polygons = f.geometry.type === "Polygon" ? [f.geometry.coordinates] : f.geometry.coordinates;
  const rings = polygons.flat().map((ring) =>
    ring.map(([lon, lat]) => {
      const [x, y] = project(lon, lat);
      minX = Math.min(minX, x); maxX = Math.max(maxX, x);
      minY = Math.min(minY, y); maxY = Math.max(maxY, y);
      return [x, y];
    }),
  );
  return { props: f.properties, rings };
});

const scale = GRID_WIDTH / (maxX - minX);
const gridHeight = Math.round((maxY - minY) * scale);
const toGrid = ([x, y]) => [Math.round((x - minX) * scale), Math.round((maxY - y) * scale)];

const lines = [`W ${GRID_WIDTH} ${gridHeight}`, `P ${minX} ${maxY} ${scale}`];
let pointCount = 0;
let countryCount = 0;
const clean = (s) => String(s ?? "").replace(/[|\n\r]/g, " ").trim();

for (const { props, rings } of projected.sort((a, b) => a.props.ADM0_A3.localeCompare(b.props.ADM0_A3))) {
  const out = [];
  for (const ring of rings) {
    let pts = ring.map(toGrid);
    // GeoJSON rings repeat the first point at the end; drop it and consecutive duplicates.
    pts = pts.filter((p, i) => i === 0 || p[0] !== pts[i - 1][0] || p[1] !== pts[i - 1][1]);
    if (pts.length > 1 && pts[0][0] === pts.at(-1)[0] && pts[0][1] === pts.at(-1)[1]) pts.pop();
    pts = douglasPeucker(pts, SIMPLIFY_TOLERANCE);
    if (pts.length < 3 || ringArea(pts) < MIN_RING_AREA) continue;
    out.push(pts);
  }
  if (out.length === 0) continue;
  lines.push(`C ${clean(props.ADM0_A3)}|${clean(props.NAME)}|${clean(props.CONTINENT)}`);
  for (const pts of out) {
    lines.push("R " + pts.map((p) => `${p[0]},${p[1]}`).join(" "));
    pointCount += pts.length;
  }
  countryCount++;
}

writeFileSync(output, lines.join("\n") + "\n");
console.log(`${countryCount} countries, ${pointCount} points, grid ${GRID_WIDTH}×${gridHeight} → ${output}`);
