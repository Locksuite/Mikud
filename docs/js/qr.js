/**
 * MikudQR — Pure-JS offline QR Code generator (Byte mode, ECC Level L, Versions 1..40).
 * Zero external dependencies; renders crisp SVG or boolean module matrices in the browser.
 */
(function (global) {
  "use strict";

  // GF(256) log/antilog tables using QR primitive polynomial 0x11D
  var EXP = new Uint8Array(512);
  var LOG = new Uint8Array(256);
  (function () {
    var x = 1;
    for (var i = 0; i < 255; i++) {
      EXP[i] = x;
      LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (var j = 255; j < 512; j++) {
      EXP[j] = EXP[j - 255];
    }
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return EXP[LOG[a] + LOG[b]];
  }

  function rsGenerator(degree) {
    var poly = [1];
    for (var i = 0; i < degree; i++) {
      var next = new Array(poly.length + 1).fill(0);
      for (var j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], EXP[i]);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncode(data, ecLen) {
    var gen = rsGenerator(ecLen);
    var rem = new Array(ecLen).fill(0);
    for (var i = 0; i < data.length; i++) {
      var factor = data[i] ^ rem[0];
      rem.shift();
      rem.push(0);
      if (factor !== 0) {
        for (var j = 0; j < ecLen; j++) {
          rem[j] ^= gfMul(gen[j + 1], factor);
        }
      }
    }
    return rem;
  }

  // Standard ISO/IEC 18004 ECC Level L block table for versions 1..40:
  // [ecCodewordsPerBlock, group1Blocks, group1DataCodewords, group2Blocks, group2DataCodewords]
  var EC_LEVEL_L = [
    null,
    [7, 1, 19, 0, 0], [10, 1, 34, 0, 0], [15, 1, 55, 0, 0], [20, 1, 80, 0, 0],
    [26, 1, 108, 0, 0], [18, 2, 68, 0, 0], [20, 2, 78, 0, 0], [24, 2, 97, 0, 0],
    [30, 2, 116, 0, 0], [18, 2, 68, 2, 69], [20, 4, 81, 0, 0], [24, 2, 92, 2, 93],
    [26, 4, 107, 0, 0], [30, 3, 115, 1, 116], [22, 5, 87, 1, 88], [24, 5, 98, 1, 99],
    [28, 1, 107, 5, 108], [30, 5, 120, 1, 121], [28, 3, 113, 4, 114], [28, 3, 107, 5, 108],
    [28, 4, 116, 4, 117], [28, 2, 111, 7, 112], [30, 4, 121, 5, 122], [30, 6, 117, 4, 118],
    [26, 8, 106, 4, 107], [28, 10, 114, 2, 115], [30, 8, 122, 4, 123], [30, 3, 117, 10, 118],
    [30, 7, 116, 7, 117], [30, 5, 115, 10, 116], [30, 13, 115, 3, 116], [30, 17, 115, 0, 0],
    [30, 17, 115, 1, 116], [30, 13, 115, 6, 116], [30, 12, 121, 7, 122], [30, 6, 121, 14, 122],
    [30, 17, 122, 4, 123], [30, 4, 122, 18, 123], [30, 20, 117, 4, 118], [30, 19, 118, 6, 119]
  ];

  var ALIGNMENT_COORDS = [
    null, [], [6, 18], [6, 22], [6, 26], [6, 30], [6, 34], [6, 22, 38], [6, 24, 42],
    [6, 26, 46], [6, 28, 50], [6, 30, 54], [6, 32, 58], [6, 34, 62], [6, 26, 46, 66],
    [6, 26, 48, 70], [6, 26, 50, 74], [6, 30, 54, 78], [6, 30, 56, 82], [6, 30, 58, 86],
    [6, 34, 62, 90], [6, 28, 50, 72, 94], [6, 26, 50, 74, 98], [6, 30, 54, 78, 102],
    [6, 28, 54, 80, 106], [6, 32, 58, 84, 110], [6, 30, 58, 86, 114], [6, 34, 62, 90, 118],
    [6, 26, 50, 74, 98, 122], [6, 30, 54, 78, 102, 126], [6, 26, 52, 78, 104, 130],
    [6, 30, 56, 82, 108, 134], [6, 34, 60, 86, 112, 138], [6, 30, 58, 86, 114, 142],
    [6, 34, 62, 90, 118, 146], [6, 30, 54, 78, 102, 126, 150], [6, 24, 50, 76, 102, 128, 154],
    [6, 28, 54, 80, 106, 132, 158], [6, 32, 58, 84, 110, 136, 162],
    [6, 26, 54, 82, 110, 138, 166], [6, 30, 58, 86, 114, 142, 170]
  ];

  function dataCapacity(version) {
    var t = EC_LEVEL_L[version];
    return t[1] * t[2] + t[3] * t[4];
  }

  function formatBits(mask) {
    // ECC Level L indicator = 01
    var data = (0x01 << 3) | mask;
    var rem = data << 10;
    for (var i = 14; i >= 10; i--) {
      if (rem & (1 << i)) rem ^= 0x537 << (i - 10);
    }
    return ((data << 10) | rem) ^ 0x5412;
  }

  function versionBits(version) {
    var rem = version << 12;
    for (var i = 17; i >= 12; i--) {
      if (rem & (1 << i)) rem ^= 0x1f25 << (i - 12);
    }
    return (version << 12) | rem;
  }

  function utf8Bytes(text) {
    return Array.from(new TextEncoder().encode(text));
  }

  function pickVersion(byteLength) {
    for (var v = 1; v <= 40; v++) {
      var countBits = v <= 9 ? 8 : 16;
      var neededBits = 4 + countBits + byteLength * 8;
      if (neededBits <= dataCapacity(v) * 8) return v;
    }
    return -1;
  }

  function buildDataCodewords(bytes, version) {
    var countBits = version <= 9 ? 8 : 16;
    var bits = [];
    function pushBits(val, len) {
      for (var i = len - 1; i >= 0; i--) bits.push((val >>> i) & 1);
    }
    pushBits(0x4, 4); // Byte mode
    pushBits(bytes.length, countBits);
    for (var i = 0; i < bytes.length; i++) pushBits(bytes[i], 8);

    var maxBits = dataCapacity(version) * 8;
    var term = Math.min(4, maxBits - bits.length);
    for (var t = 0; t < term; t++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);

    var data = [];
    for (var b = 0; b < bits.length; b += 8) {
      var cw = 0;
      for (var k = 0; k < 8; k++) cw = (cw << 1) | bits[b + k];
      data.push(cw);
    }
    var pad = [0xec, 0x11];
    var p = 0;
    while (data.length < dataCapacity(version)) {
      data.push(pad[p++ % 2]);
    }
    return data;
  }

  function interleaveBlocks(data, version) {
    var t = EC_LEVEL_L[version];
    var ecLen = t[0];
    var blocks = [];
    var pos = 0;
    var g;
    for (g = 0; g < t[1]; g++) {
      blocks.push(data.slice(pos, pos + t[2]));
      pos += t[2];
    }
    for (g = 0; g < t[3]; g++) {
      blocks.push(data.slice(pos, pos + t[4]));
      pos += t[4];
    }

    var ecBlocks = blocks.map(function (bl) {
      return rsEncode(bl, ecLen);
    });

    var out = [];
    var maxDataLen = Math.max.apply(null, blocks.map(function (b) { return b.length; }));
    for (var i = 0; i < maxDataLen; i++) {
      for (var j = 0; j < blocks.length; j++) {
        if (i < blocks[j].length) out.push(blocks[j][i]);
      }
    }
    for (var e = 0; e < ecLen; e++) {
      for (var k = 0; k < ecBlocks.length; k++) {
        out.push(ecBlocks[k][e]);
      }
    }
    return out;
  }

  function createMatrix(n) {
    var m = [];
    for (var i = 0; i < n; i++) m.push(new Array(n).fill(null));
    return m;
  }

  function placeFunctionPatterns(m, version) {
    var n = m.length;
    function finder(row, col) {
      for (var r = -1; r <= 7; r++) {
        for (var c = -1; c <= 7; c++) {
          var fr = row + r, fc = col + c;
          if (fr < 0 || fr >= n || fc < 0 || fc >= n) continue;
          var dark =
            (r >= 0 && r <= 6 && (c === 0 || c === 6)) ||
            (c >= 0 && c <= 6 && (r === 0 || r === 6)) ||
            (r >= 2 && r <= 4 && c >= 2 && c <= 4);
          m[fr][fc] = dark ? 1 : 0;
        }
      }
    }
    finder(0, 0);
    finder(0, n - 7);
    finder(n - 7, 0);

    // Alignment patterns BEFORE timing lines so alignment centers on row/col 6 are placed properly
    var coords = ALIGNMENT_COORDS[version];
    for (var a = 0; a < coords.length; a++) {
      for (var b = 0; b < coords.length; b++) {
        var fr = coords[a], fc = coords[b];
        if (m[fr][fc] !== null) continue;
        for (var dr = -2; dr <= 2; dr++) {
          for (var dc = -2; dc <= 2; dc++) {
            var isDark = Math.max(Math.abs(dr), Math.abs(dc)) !== 1;
            m[fr + dr][fc + dc] = isDark ? 1 : 0;
          }
        }
      }
    }

    // Timing patterns
    for (var i = 8; i < n - 8; i++) {
      var v = i % 2 === 0 ? 1 : 0;
      if (m[6][i] === null) m[6][i] = v;
      if (m[i][6] === null) m[i][6] = v;
    }

    // Fixed dark module
    m[n - 8][8] = 1;

    // Version info blocks (v7+)
    if (version >= 7) {
      var vb = versionBits(version);
      for (var idx = 0; idx < 18; idx++) {
        var bit = (vb >> idx) & 1;
        var r2 = Math.floor(idx / 3);
        var c2 = idx % 3;
        m[r2][n - 11 + c2] = bit;
        m[n - 11 + c2][r2] = bit;
      }
    }
  }

  function formatPositions(n) {
    var pos = [];
    var i;
    // Vertical copy (column 8)
    for (i = 0; i < 15; i++) {
      if (i < 6) pos.push([i, 8]);
      else if (i < 8) pos.push([i + 1, 8]);
      else pos.push([n - 15 + i, 8]);
    }
    // Horizontal copy (row 8)
    for (i = 0; i < 15; i++) {
      if (i < 8) pos.push([8, n - 1 - i]);
      else if (i === 8) pos.push([8, 7]);
      else pos.push([8, 14 - i]);
    }
    return pos;
  }

  function placeFormatInfo(m, mask) {
    var n = m.length;
    var bits = formatBits(mask);
    var pos = formatPositions(n);
    for (var i = 0; i < 15; i++) {
      var bit = (bits >> i) & 1;
      m[pos[i][0]][pos[i][1]] = bit;
      m[pos[15 + i][0]][pos[15 + i][1]] = bit;
    }
  }

  function placeDataBits(m, codewords, reserved) {
    var n = m.length;
    var bitIdx = 0;
    var totalBits = codewords.length * 8;
    var upward = true;
    for (var col = n - 1; col > 0; col -= 2) {
      if (col === 6) col--;
      for (var step = 0; step < n; step++) {
        var row = upward ? n - 1 - step : step;
        for (var d = 0; d < 2; d++) {
          var c = col - d;
          if (reserved[row][c]) continue;
          var bit = 0;
          if (bitIdx < totalBits) {
            bit = (codewords[bitIdx >> 3] >> (7 - (bitIdx & 7))) & 1;
          }
          bitIdx++;
          m[row][c] = bit;
        }
      }
      upward = !upward;
    }
  }

  function maskCondition(mask, row, col) {
    switch (mask) {
      case 0: return (row + col) % 2 === 0;
      case 1: return row % 2 === 0;
      case 2: return col % 3 === 0;
      case 3: return (row + col) % 3 === 0;
      case 4: return (Math.floor(row / 2) + Math.floor(col / 3)) % 2 === 0;
      case 5: return ((row * col) % 2) + ((row * col) % 3) === 0;
      case 6: return (((row * col) % 2) + ((row * col) % 3)) % 2 === 0;
      case 7: return (((row + col) % 2) + ((row * col) % 3)) % 2 === 0;
    }
    return false;
  }

  function computePenalty(m) {
    var n = m.length, total = 0, i, j, run, prev;

    // Rule 1: >=5 consecutive modules of same color
    for (i = 0; i < n; i++) {
      run = 1; prev = m[i][0];
      for (j = 1; j < n; j++) {
        if (m[i][j] === prev) run++;
        else {
          if (run >= 5) total += 3 + (run - 5);
          run = 1; prev = m[i][j];
        }
      }
      if (run >= 5) total += 3 + (run - 5);

      run = 1; prev = m[0][i];
      for (j = 1; j < n; j++) {
        if (m[j][i] === prev) run++;
        else {
          if (run >= 5) total += 3 + (run - 5);
          run = 1; prev = m[j][i];
        }
      }
      if (run >= 5) total += 3 + (run - 5);
    }

    // Rule 2: 2x2 solid blocks
    for (i = 0; i < n - 1; i++) {
      for (j = 0; j < n - 1; j++) {
        var v = m[i][j];
        if (v === m[i][j + 1] && v === m[i + 1][j] && v === m[i + 1][j + 1]) total += 3;
      }
    }

    // Rule 3: 1:1:3:1:1 finder-like patterns
    var patA = [1, 0, 1, 1, 1, 0, 1, 0, 0, 0, 0];
    var patB = [0, 0, 0, 0, 1, 0, 1, 1, 1, 0, 1];
    function matches(getter, len, start, pat) {
      for (var k = 0; k < pat.length; k++) {
        if (start + k >= len || getter(start + k) !== pat[k]) return false;
      }
      return true;
    }
    for (i = 0; i < n; i++) {
      var rowGetter = (function (r) { return function (x) { return m[r][x]; }; })(i);
      var colGetter = (function (c) { return function (x) { return m[x][c]; }; })(i);
      for (j = 0; j <= n - 11; j++) {
        if (matches(rowGetter, n, j, patA) || matches(rowGetter, n, j, patB)) total += 40;
        if (matches(colGetter, n, j, patA) || matches(colGetter, n, j, patB)) total += 40;
      }
    }

    // Rule 4: dark/light balance
    var darkCount = 0;
    for (i = 0; i < n; i++) {
      for (j = 0; j < n; j++) {
        if (m[i][j]) darkCount++;
      }
    }
    var pct = (darkCount * 100) / (n * n);
    total += Math.floor(Math.abs(pct - 50) / 5) * 10;
    return total;
  }

  function encode(text) {
    var bytes = utf8Bytes(text);
    var version = pickVersion(bytes.length);
    if (version < 0) {
      throw new Error("QR payload exceeds maximum capacity (" + bytes.length + " bytes)");
    }
    var codewords = interleaveBlocks(buildDataCodewords(bytes, version), version);
    var n = version * 4 + 17;

    var base = createMatrix(n);
    placeFunctionPatterns(base, version);
    var reserved = [];
    for (var i = 0; i < n; i++) {
      reserved.push(base[i].map(function (v) { return v !== null; }));
    }
    formatPositions(n).forEach(function (p) {
      reserved[p[0]][p[1]] = true;
    });

    var best = null;
    for (var mask = 0; mask < 8; mask++) {
      var m = base.map(function (row) { return row.slice(); });
      placeDataBits(m, codewords, reserved);
      for (var r = 0; r < n; r++) {
        for (var c = 0; c < n; c++) {
          if (!reserved[r][c] && maskCondition(mask, r, c)) m[r][c] ^= 1;
        }
      }
      placeFormatInfo(m, mask);
      var pen = computePenalty(m);
      if (best === null || pen < best.penalty) {
        best = { matrix: m, version: version, mask: mask, penalty: pen };
      }
    }
    return best;
  }

  function toSvg(text, options) {
    options = options || {};
    var margin = options.margin === undefined ? 4 : options.margin;
    var size = options.size || 280;
    var label = options.ariaLabel || "Mikud Provisioning QR Code";
    var fg = options.fg || "#000000";
    var bg = options.bg || "#FFFFFF";
    var res = encode(text);
    var n = res.matrix.length;
    var total = n + margin * 2;
    var path = "";
    for (var r = 0; r < n; r++) {
      for (var c = 0; c < n; c++) {
        if (res.matrix[r][c]) {
          path += "M" + (c + margin) + " " + (r + margin) + "h1v1h-1z";
        }
      }
    }
    var safeLabel = String(label).replace(/"/g, "&quot;");
    return (
      '<svg xmlns="http://www.w3.org/2000/svg" width="' + size + '" height="' + size +
      '" viewBox="0 0 ' + total + " " + total + '" shape-rendering="crispEdges" ' +
      'role="img" aria-label="' + safeLabel + '">' +
      '<rect width="' + total + '" height="' + total + '" fill="' + bg + '"/>' +
      '<path d="' + path + '" fill="' + fg + '"/></svg>'
    );
  }

  var api = { encode: encode, toSvg: toSvg };
  global.MikudQR = api;
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  }
})(typeof window !== "undefined" ? window : globalThis);
