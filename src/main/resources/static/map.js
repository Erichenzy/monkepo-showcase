(() => {
  // Two physical pixels per brush stroke. Coordinates in each tile run from 0 to 31.
  const tile = 32;
  const fox = [
    '     ##             ##  ',
    '     #o##         ##o#  ',
    '     #goO#       #Ogo#  ',
    '     #gwOo#######oOwo#  ',
    '     #gwpogggggggopwo#  ',
    '     #gpooyyyggggoopo#  ',
    '      #ggyygggggggoo#   ',
    '     #gygggggggggggoo#  ',
    '     #gggggggggggggoo#  ',
    '    #oggg##gggggg##go#  ',
    '    #wwgg#tgggggg#tgw#  ',
    '    #wwwg##gggwgg##ww#  ',
    '   #wwpwwwww####wwwwww# ',
    '    #wwwwwwww##wwwwws#  ',
    '     ##sswwwwwwwwws##   ',
    ' ##   #OO#########Oo#   ',
    '#ww#  #bbbbbbbbbbbb#    ',
    '#wws#bb###bbbb###yb#    ',
    '#swwo##goowwwwwooyg#    ',
    ' #soog#ggowwwssoggo#    ',
    ' #oggg#gooosssoogoo#    ',
    '  #ooo#OO#ooooo#OO#     ',
    '   ####tt#######tt#     ',
    '      ####     ####     ',
  ];
  const fur = {
    '#': '#402234', t: '#1c2435', o: '#ea5d20', O: '#9d3d29',
    g: '#ff9123', y: '#ffdc57', w: '#fffbe2', s: '#ffd6a2',
    p: '#ff9177', b: '#08779a',
  };

  window.drawMap = function drawMap(canvas, world, position, finished) {
    const cols = world.rows[0].length;
    const rows = world.rows.length;
    canvas.width = cols * tile * 2;
    canvas.height = rows * tile * 2;
    canvas.style.imageRendering = 'pixelated';
    const ctx = canvas.getContext('2d');
    ctx.scale(2, 2);
    const rect = (x, y, w, h, color) => {
      ctx.fillStyle = color;
      ctx.fillRect(x, y, w, h);
    };
    const dot = (x, y, color) => rect(x, y, 1, 1, color);
    function oval(x, y, rx, ry, color) {
      for (let i = -ry; i <= ry; i++) {
        const span = Math.floor(rx * Math.sqrt(1 - (i / (ry + .35)) ** 2));
        rect(x - span, y + i, 2 * span + 1, 1, color);
      }
    }

    function flower(x, y, petals) {
      rect(x, y + 1, 1, 3, '#38845b');
      rect(x - 2, y + 2, 2, 1, '#509657');
      rect(x - 1, y, 3, 1, petals);
      rect(x, y - 1, 1, 3, petals);
      dot(x, y, '#ffae30');
    }

    function grass(col, row) {
      let seed = 739 * (row * cols + col + 1);
      const pick = n => {
        seed = (seed * 16807) % 2147483647;
        return seed % n;
      };
      const pale = (col + row) % 2 === 0;
      rect(0, 0, tile, tile, pale ? '#91d984' : '#83d28a');
      rect(0, 0, 32, 1, '#a7e491');
      rect(0, 31, 32, 1, '#6ec087');
      rect(31, 1, 1, 30, '#76c888');
      for (let i = 0; i < 18; i++) {
        rect(2 + pick(26), 2 + pick(28), pick(3) + 1, 1, pick(2) ? '#b0e88d' : '#72c885');
      }
      for (let i = 0; i < 4; i++) {
        const x = 3 + pick(25), y = 4 + pick(25);
        rect(x, y, 3, 1, '#60b979');
        rect(x + 1, y - 2, 1, 2, '#60b979');
        dot(x - 1, y - 1, '#60b979');
        dot(x + 3, y - 1, '#60b979');
        dot(x + 2, y - 1, '#ceee88');
      }
      if (pick(3) === 0) {
        const x = 4 + pick(19), y = 5 + pick(21);
        const petals = ['#fffacd', '#ffadad', '#fff285'][pick(3)];
        flower(x, y, petals);
        flower(x + 5, y - 2, petals);
      }
    }

    function tree(blue) {
      const [edge, shade, leaves, light, sun] = blue
        ? ['#144c48', '#136259', '#1d8a69', '#3ab677', '#78d985']
        : ['#1b5346', '#1a7052', '#319550', '#69be51', '#b0df61'];
      oval(17, 25, 13, 4, '#50a36b');
      oval(16, 26, 9, 2, '#36845d');
      rect(12, 19, 8, 9, '#473334');
      rect(10, 27, 12, 2, '#473334');
      rect(13, 21, 5, 6, '#945436');
      rect(13, 22, 2, 5, '#e5954c');
      dot(12, 27, '#cf7947');
      dot(18, 27, '#945436');
      // Overlapping clusters share one silhouette and cast shade on lower branches.
      const clusters = [[8, 16, 6], [22, 16, 7], [15, 18, 7], [9, 11, 6], [21, 11, 6], [15, 8, 7]];
      for (const [x, y, r] of clusters) oval(x, y, r, r, edge);
      for (const [x, y, r] of clusters) {
        oval(x, y, r - 1, r - 1, shade);
        oval(x - 1, y - 1, r - 2, r - 2, leaves);
        oval(x - 2, y - 2, r - 3, r - 3, light);
        rect(x - 3, y - 4, 3, 1, sun);
        rect(x - 4, y - 3, 2, 1, sun);
        rect(x + 1, y - 2, 2, 1, light);
        dot(x + 1, y, sun);
        rect(x - 2, y + 3, 2, 1, shade);
      }
      flower(5, 25, '#fff4c5');
      flower(25, 26, '#ffac98');
    }

    function sparkle(x, y) {
      rect(x - 1, y, 3, 1, '#fff886');
      rect(x, y - 2, 1, 5, '#fff886');
      dot(x, y, '#fff');
    }

    function flag() {
      oval(16, 26, 12, 4, '#57a462');
      oval(15, 25, 11, 4, '#955a34');
      oval(15, 24, 10, 3, '#ffd558');
      oval(15, 24, 8, 2, '#ffef93');
      rect(9, 4, 3, 21, '#663b35');
      rect(10, 5, 1, 19, '#ffcf64');
      for (let j = 0; j < 12; j++) {
        const width = 16 - Math.min(j, 11 - j);
        rect(11, 6 + j, width, 1, '#753538');
        if (j && j < 11) rect(12, 6 + j, width - 3, 1, j > 7 ? '#db552a' : '#ff7a31');
      }
      rect(12, 7, 13, 1, '#ffd364');
      oval(10, 4, 2, 2, '#723d27');
      oval(10, 4, 1, 1, '#ffdc47');
      dot(9, 3, '#ffffd6');
      for (let j = -2; j <= 2; j++) rect(14 + Math.abs(j), 12 + j, 5 - 2 * Math.abs(j), 1, '#fff78e');
      sparkle(5, 14);
      sparkle(25, 21);
    }

    function player() {
      oval(16, 27, 12, 3, '#459660');
      oval(16, 26, 11, 3, finished ? '#ffcd43' : '#e6fcab');
      oval(16, 26, 8, 2, '#609356');
      fox.forEach((line, y) => {
        for (let x = 0; x < line.length; x++) {
          if (line[x] !== ' ') dot(x + 3, y + 4, fur[line[x]]);
        }
      });
      if (finished) {
        sparkle(4, 8);
        sparkle(28, 14);
        sparkle(16, 3);
      }
    }

    world.rows.forEach((line, y) => {
      for (let x = 0; x < cols; x++) {
        ctx.save();
        ctx.translate(x * tile, y * tile);
        grass(x, y);
        if (line[x] === '#') tree((x + y) % 2 === 1);
        if (position && x === position.x && y === position.y) player();
        else if (line[x] === 'E') flag();
        ctx.restore();
      }
    });
  };
})();
