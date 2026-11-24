(function (global) {
  'use strict';

  // Inlined into the offline editor; consume the same models and PNGs as the client pack.
  const STRIDE = 9;
  const DEG = Math.PI / 180;
  const FACE_POINTS = {
    down: [[0, 0, 1], [0, 0, 0], [1, 0, 0], [1, 0, 1]],
    up: [[0, 1, 0], [0, 1, 1], [1, 1, 1], [1, 1, 0]],
    north: [[1, 1, 0], [1, 0, 0], [0, 0, 0], [0, 1, 0]],
    south: [[0, 1, 1], [0, 0, 1], [1, 0, 1], [1, 1, 1]],
    west: [[0, 1, 0], [0, 0, 0], [0, 0, 1], [0, 1, 1]],
    east: [[1, 1, 1], [1, 0, 1], [1, 0, 0], [1, 1, 0]]
  };
  const TRIANGLES = [0, 1, 2, 0, 2, 3];
  const UV_CORNERS = [[0, 0], [0, 1], [1, 1], [1, 0]];
  const identity = () => new Float32Array([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
  const clamp = (value, min, max) => Math.min(max, Math.max(min, value));
  const finite = (value, fallback) => Number.isFinite(Number(value)) ? Number(value) : fallback;
  const vector = (value, fallback) => Array.isArray(value) ? value.map((v, i) => finite(v, fallback[i])) : [...fallback];

  function multiply(a, b) {
    const result = new Float32Array(16);
    for (let column = 0; column < 4; column++) {
      for (let row = 0; row < 4; row++) {
        for (let k = 0; k < 4; k++) result[column * 4 + row] += a[k * 4 + row] * b[column * 4 + k];
      }
    }
    return result;
  }

  function translate(point) {
    const result = identity();
    result[12] = point[0]; result[13] = point[1]; result[14] = point[2];
    return result;
  }

  function scaleMatrix(scale) {
    const result = identity();
    result[0] = scale[0]; result[5] = scale[1]; result[10] = scale[2];
    return result;
  }

  function rotation(axis, radians) {
    const result = identity(), c = Math.cos(radians), s = Math.sin(radians);
    if (axis === 'x') { result[5] = c; result[6] = s; result[9] = -s; result[10] = c; }
    else if (axis === 'z') { result[0] = c; result[1] = s; result[4] = -s; result[5] = c; }
    else { result[0] = c; result[2] = -s; result[8] = s; result[10] = c; }
    return result;
  }

  function euler(angles) {
    return multiply(multiply(rotation('z', angles[2]), rotation('y', angles[1])), rotation('x', angles[0]));
  }

  function quaternion(values) {
    const q = Array.from({length: 4}, (_, i) => finite(values?.[i], i === 3 ? 1 : 0));
    const length = Math.hypot(...q);
    if (length < 1e-12) return identity();
    const [x, y, z, w] = q.map(value => value / length), result = identity();
    result[0] = 1 - 2 * (y * y + z * z); result[1] = 2 * (x * y + z * w); result[2] = 2 * (x * z - y * w);
    result[4] = 2 * (x * y - z * w); result[5] = 1 - 2 * (x * x + z * z); result[6] = 2 * (y * z + x * w);
    result[8] = 2 * (x * z + y * w); result[9] = 2 * (y * z - x * w); result[10] = 1 - 2 * (x * x + y * y);
    return result;
  }

  function transformPoint(matrix, point) {
    return [
      matrix[0] * point[0] + matrix[4] * point[1] + matrix[8] * point[2] + matrix[12],
      matrix[1] * point[0] + matrix[5] * point[1] + matrix[9] * point[2] + matrix[13],
      matrix[2] * point[0] + matrix[6] * point[1] + matrix[10] * point[2] + matrix[14]
    ];
  }

  function normalOf(a, b, c) {
    const u = b.map((value, i) => value - a[i]), v = c.map((value, i) => value - a[i]);
    const result = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]];
    const length = Math.hypot(...result) || 1;
    return result.map(value => value / length);
  }

  function color(value = '#ffffff') {
    if (Array.isArray(value)) return [finite(value[0], 1), finite(value[1], 1), finite(value[2], 1), finite(value[3], 1)];
    const hex = String(value).replace(/^#/, '');
    if (/^[0-9a-f]{3,4}$/i.test(hex)) return color('#' + [...hex].map(v => v + v).join(''));
    if (/^[0-9a-f]{6}([0-9a-f]{2})?$/i.test(hex)) return [0, 2, 4, 6].map((at, i) => i === 3 && hex.length < 8 ? 1 : parseInt(hex.slice(at, at + 2), 16) / 255);
    const rgba = String(value).match(/^rgba?\(\s*([\d.]+)[, ]+([\d.]+)[, ]+([\d.]+)(?:\s*[,/]\s*([\d.]+))?\s*\)$/i);
    return rgba ? [Number(rgba[1]) / 255, Number(rgba[2]) / 255, Number(rgba[3]) / 255, rgba[4] == null ? 1 : Number(rgba[4])] : [1, 1, 1, 1];
  }

  function defaultUV(face, low, high) {
    if (face === 'down') return [low[0], 16 - high[2], high[0], 16 - low[2]];
    if (face === 'up') return [low[0], low[2], high[0], high[2]];
    if (face === 'north') return [16 - high[0], 16 - high[1], 16 - low[0], 16 - low[1]];
    if (face === 'south') return [low[0], 16 - high[1], high[0], 16 - low[1]];
    if (face === 'west') return [low[2], 16 - high[1], high[2], 16 - low[1]];
    return [16 - high[2], 16 - high[1], 16 - low[2], 16 - low[1]];
  }

  function weaponFrame(weapon, progress, empowered = false) {
    if (!weapon) return {phase: '', model: null, frame: -1};
    if (progress == null) {
      const phase = empowered ? 'charged' : 'idle';
      return {phase, model: weapon.states?.[phase], frame: -1};
    }
    const prefix = empowered ? 'charged_attack' : 'attack';
    const fractions = weapon.animation?.frameFractions || [0, .16, .32, .48, .68, .84];
    const age = clamp(finite(progress, 0), 0, .999999);
    let frame = 0;
    for (let index = 1; index < fractions.length; index++) if (age >= fractions[index]) frame = index;
    const phase = prefix + '_' + frame;
    return {phase, model: weapon.states?.[phase] || weapon.states?.[prefix], frame};
  }

  function create(canvas, assets = {}) {
    let gl, program, uniforms, attributes, dynamicBuffer, whiteTexture, lost = false, disposed = false;
    let camera = {}, projection = identity();
    const resolved = new Map(), meshes = new Map(), images = new Map(), entries = [];
    const missing = new Set();
    const stats = {models: 0, cubes: 0, floors: 0, sprites: 0, drawCalls: 0, triangles: 0, pendingTextures: 0};
    const api = {supported: false, error: '', stats, missing, ready: Promise.resolve(), begin, model, cube, block, floor, sprite, line, end, project, dispose};

    function shader(type, source) {
      const result = gl.createShader(type);
      gl.shaderSource(result, source); gl.compileShader(result);
      if (!gl.getShaderParameter(result, gl.COMPILE_STATUS)) {
        const message = gl.getShaderInfoLog(result); gl.deleteShader(result);
        throw new Error(message || 'Could not compile the preview shader.');
      }
      return result;
    }

    function initialize() {
      const vertex = shader(gl.VERTEX_SHADER, `
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec2 aUV;
        attribute float aShade;
        uniform mat4 uProjection;
        uniform mat4 uModel;
        uniform mat3 uNormal;
        varying vec2 vUV;
        varying float vLight;
        void main() {
          vec3 normal = normalize(uNormal * aNormal);
          float light = clamp(0.5 + 0.5 * max(normal.y, 0.0) + 0.1 * abs(normal.x) + 0.3 * abs(normal.z), 0.5, 1.0);
          vLight = mix(1.0, light, aShade);
          vUV = aUV;
          gl_Position = uProjection * uModel * vec4(aPosition, 1.0);
        }
      `);
      const fragment = shader(gl.FRAGMENT_SHADER, `
        precision mediump float;
        uniform sampler2D uTexture;
        uniform vec4 uTint;
        uniform vec3 uFrame;
        uniform float uNextFrame;
        varying vec2 vUV;
        varying float vLight;
        void main() {
          vec4 surface = texture2D(uTexture, vec2(vUV.x, 1.0 - (uFrame.x + vUV.y) / uFrame.y));
          if (uFrame.z > 0.0) {
            vec4 nextSurface = texture2D(uTexture, vec2(vUV.x, 1.0 - (uNextFrame + vUV.y) / uFrame.y));
            surface = mix(surface, nextSurface, uFrame.z);
          }
          surface *= uTint;
          if (surface.a < 0.02) discard;
          gl_FragColor = vec4(surface.rgb * vLight, surface.a);
        }
      `);
      program = gl.createProgram();
      gl.attachShader(program, vertex); gl.attachShader(program, fragment); gl.linkProgram(program);
      gl.deleteShader(vertex); gl.deleteShader(fragment);
      if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(program) || 'Could not link the preview shader.');
      attributes = Object.fromEntries(['Position', 'Normal', 'UV', 'Shade'].map(name => [name, gl.getAttribLocation(program, 'a' + name)]));
      uniforms = Object.fromEntries(['Projection', 'Model', 'Normal', 'Texture', 'Tint', 'Frame', 'NextFrame'].map(name => [name, gl.getUniformLocation(program, 'u' + name)]));
      dynamicBuffer = gl.createBuffer();
      whiteTexture = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, whiteTexture);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array([255, 255, 255, 255]));
      textureOptions();
      gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); gl.enable(gl.CULL_FACE); gl.cullFace(gl.BACK);
      gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
      api.supported = true; api.error = ''; lost = false;
    }

    function textureOptions() {
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    }

    function loadImage(key, source) {
      const image = new Image(), record = {image, loaded: false, texture: null, pixels: null, error: '', alphaCache: new Map()};
      images.set(key, record);
      return new Promise(resolve => {
        image.onload = () => { record.loaded = true; resolve(); };
        image.onerror = () => { record.error = 'Could not decode texture ' + key; missing.add(key); resolve(); };
        image.src = source;
      });
    }

    function imagePixels(record) {
      if (!record?.loaded) return null;
      if (!record.pixels) {
        const imageCanvas = document.createElement('canvas');
        imageCanvas.width = record.image.width; imageCanvas.height = record.image.height;
        const context = imageCanvas.getContext('2d', {willReadFrequently: true});
        if (!context) return null;
        try {
          context.drawImage(record.image, 0, 0);
          record.pixels = context.getImageData(0, 0, imageCanvas.width, imageCanvas.height).data;
        } catch (_) { return null; }
      }
      return record.pixels;
    }

    function frameCount(key, record) {
      return Math.max(1, Math.floor(finite(assets.textureMeta?.[key]?.frames, record ? record.image.height / record.image.width : 1)));
    }

    function faceTranslucent(key, uv) {
      const record = images.get(key), pixels = imagePixels(record);
      if (!pixels) return false;
      const cacheKey = uv.join('/');
      if (record.alphaCache.has(cacheKey)) return record.alphaCache.get(cacheKey);
      const width = record.image.width, height = record.image.height / frameCount(key, record);
      const x0 = clamp(Math.floor(Math.min(uv[0], uv[2]) / 16 * width), 0, width - 1);
      const x1 = clamp(Math.ceil(Math.max(uv[0], uv[2]) / 16 * width), x0 + 1, width);
      const y0 = clamp(Math.floor(Math.min(uv[1], uv[3]) / 16 * height), 0, height - 1);
      const y1 = clamp(Math.ceil(Math.max(uv[1], uv[3]) / 16 * height), y0 + 1, height);
      let translucent = false;
      for (let frame = 0; frame < frameCount(key, record) && !translucent; frame++) {
        for (let y = y0; y < y1 && !translucent; y++) {
          for (let x = x0; x < x1; x++) {
            const alpha = pixels[((y + frame * height) * width + x) * 4 + 3];
            if (alpha > 0 && alpha < 255) { translucent = true; break; }
          }
        }
      }
      record.alphaCache.set(cacheKey, translucent);
      return translucent;
    }

    function texture(key) {
      if (key === '@white') return whiteTexture;
      const record = images.get(key);
      if (!record?.loaded) { if (record && !record.error) stats.pendingTextures++; else missing.add(key); return null; }
      if (!record.texture) {
        if (Math.max(record.image.width, record.image.height) > gl.getParameter(gl.MAX_TEXTURE_SIZE)) { missing.add(key); return null; }
        record.texture = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, record.texture);
        gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
        gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, record.image);
        textureOptions();
      }
      return record.texture;
    }

    function resolveModel(id, trail = new Set()) {
      if (resolved.has(id)) return resolved.get(id);
      if (trail.has(id) || trail.size >= 32) return null;
      const source = assets.models?.[id];
      if (!source) return null;
      trail.add(id);
      const parent = source.parent && resolveModel(source.parent.includes(':') ? source.parent : 'minecraft:' + source.parent, trail);
      trail.delete(id);
      const result = {...parent, ...source, textures: {...parent?.textures, ...source.textures}, display: {...parent?.display, ...source.display}};
      result.generated = parent?.generated || /(?:^|:)item\/(?:generated|handheld)$/.test(source.parent || '');
      if (!result.elements && /(?:^|:)block\/cube_all$/.test(source.parent || '')) {
        result.elements = [{from: [0, 0, 0], to: [16, 16, 16], faces: Object.fromEntries(Object.keys(FACE_POINTS).map(face => [face, {texture: '#all'}]))}];
      }
      resolved.set(id, result);
      return result;
    }

    function textureKey(model, reference) {
      let key = reference;
      const visited = new Set();
      while (typeof key === 'string' && key.startsWith('#')) {
        if (visited.has(key)) return null;
        visited.add(key); key = model.textures?.[key.slice(1)];
      }
      return typeof key === 'string' ? (key.includes(':') ? key : 'minecraft:' + key) : null;
    }

    function addQuad(groups, points, uv, key, shade = true, tintIndex = -1, translucent = false, uvRotation = 0) {
      if (!key) return;
      const groupKey = key + '/' + tintIndex + '/' + translucent;
      if (!groups.has(groupKey)) groups.set(groupKey, {texture: key, tintIndex, translucent, values: []});
      const group = groups.get(groupKey), normal = normalOf(...points.slice(0, 3));
      for (const index of TRIANGLES) {
        const corner = UV_CORNERS[(index + Math.round(uvRotation / 90) + 4) % 4];
        group.values.push(...points[index], ...normal, (uv[0] + (uv[2] - uv[0]) * corner[0]) / 16,
          (uv[1] + (uv[3] - uv[1]) * corner[1]) / 16, shade ? 1 : 0);
      }
    }

    function elementMatrix(element) {
      const turn = element.rotation;
      if (!turn) return identity();
      const origin = vector(turn.origin, [8, 8, 8]).map(value => value / 16), angle = finite(turn.angle, 0) * DEG;
      const scale = [1, 1, 1];
      if (turn.rescale) for (let i = 0; i < 3; i++) if ('xyz'[i] !== turn.axis) scale[i] = 1 / Math.max(.001, Math.abs(Math.cos(angle)));
      return multiply(multiply(multiply(translate(origin), rotation(turn.axis, angle)), scaleMatrix(scale)), translate(origin.map(value => -value)));
    }

    function generatedModel(model, groups) {
      for (let layer = 0; layer < 5; layer++) {
        const key = textureKey(model, '#layer' + layer);
        if (!key) continue;
        const z0 = 7.5 / 16 + layer * .0005, z1 = 8.5 / 16 + layer * .0005;
        const translucent = faceTranslucent(key, [0, 0, 16, 16]);
        addQuad(groups, [[0, 1, z1], [0, 0, z1], [1, 0, z1], [1, 1, z1]], [0, 0, 16, 16], key, false, layer, translucent);
        addQuad(groups, [[1, 1, z0], [1, 0, z0], [0, 0, z0], [0, 1, z0]], [16, 0, 0, 16], key, false, layer, translucent);
        const record = images.get(key), pixels = imagePixels(record);
        if (!pixels) continue;
        const width = record.image.width, height = record.image.height / frameCount(key, record);
        const solid = (x, y) => x >= 0 && y >= 0 && x < width && y < height && pixels[(y * width + x) * 4 + 3] > 0;
        for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) {
          if (!solid(x, y)) continue;
          const x0 = x / width, x1 = (x + 1) / width, y0 = 1 - (y + 1) / height, y1 = 1 - y / height;
          const uv = [(x + .5) / width * 16, (y + .5) / height * 16, (x + .5) / width * 16, (y + .5) / height * 16];
          if (!solid(x - 1, y)) addQuad(groups, [[x0, y1, z0], [x0, y0, z0], [x0, y0, z1], [x0, y1, z1]], uv, key, false, layer, translucent);
          if (!solid(x + 1, y)) addQuad(groups, [[x1, y1, z1], [x1, y0, z1], [x1, y0, z0], [x1, y1, z0]], uv, key, false, layer, translucent);
          if (!solid(x, y - 1)) addQuad(groups, [[x0, y1, z0], [x0, y1, z1], [x1, y1, z1], [x1, y1, z0]], uv, key, false, layer, translucent);
          if (!solid(x, y + 1)) addQuad(groups, [[x0, y0, z1], [x0, y0, z0], [x1, y0, z0], [x1, y0, z1]], uv, key, false, layer, translucent);
        }
      }
    }

    function geometry(id) {
      const model = resolveModel(id);
      if (!model) { missing.add(id); return null; }
      const signature = Object.values(model.textures || {}).map(reference => textureKey(model, reference))
        .filter(Boolean).map(key => images.get(key)?.loaded ? '1' : '0').join('');
      const prior = meshes.get(id);
      if (prior?.signature === signature) return prior;
      if (prior) for (const group of prior.groups) if (group.buffer) gl.deleteBuffer(group.buffer);
      const groups = new Map();
      for (const element of model.elements || []) {
        const low = vector(element.from, [0, 0, 0]), high = vector(element.to, [16, 16, 16]), matrix = elementMatrix(element);
        for (const [face, definition] of Object.entries(element.faces || {})) {
          if (!FACE_POINTS[face]) continue;
          const points = FACE_POINTS[face].map(bits => bits.map((bit, i) => (bit ? high[i] : low[i]) / 16)).map(point => transformPoint(matrix, point));
          const uv = definition.uv || defaultUV(face, low, high), key = textureKey(model, definition.texture);
          addQuad(groups, points, uv, key, element.shade !== false, finite(definition.tintindex, -1), faceTranslucent(key, uv), definition.rotation || 0);
        }
      }
      if (!(model.elements || []).length && model.generated) generatedModel(model, groups);
      const result = {model, signature, groups: [...groups.values()].map(group => ({...group, values: new Float32Array(group.values), buffer: null}))};
      for (const group of result.groups) {
        group.count = group.values.length / STRIDE; group.buffer = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, group.buffer); gl.bufferData(gl.ARRAY_BUFFER, group.values, gl.STATIC_DRAW);
      }
      if (meshes.size >= 512) {
        const oldest = meshes.keys().next().value;
        for (const group of meshes.get(oldest).groups) gl.deleteBuffer(group.buffer);
        meshes.delete(oldest);
      }
      meshes.set(id, result);
      return result;
    }

    function poseMatrix(pose, model = {}, centered = true) {
      if (pose.matrix?.length === 16) return new Float32Array(pose.matrix);
      const position = vector(pose.position, [0, 0, 0]), angles = vector(pose.rotate || pose.rotation, [0, 0, 0]);
      const scale = typeof pose.scale === 'number' ? [pose.scale, pose.scale, pose.scale] : vector(pose.scale, [1, 1, 1]);
      // Native ItemDisplay composes quaternion rotations; Euler order would tilt wings incorrectly.
      const turn = pose.quaternion ? quaternion(pose.quaternion) : euler(angles);
      let result = multiply(multiply(translate(position), turn), scaleMatrix(scale));
      const display = pose.display || pose.itemTransform;
      // ItemDisplay NONE adds this turn; FIXED and the hand contexts must not inherit it.
      if (display === 'none') result = multiply(result, rotation('y', Math.PI));
      else if (display && model.display?.[display]) {
        const transform = model.display[display];
        result = multiply(result, translate(vector(transform.translation, [0, 0, 0]).map(value => value / 16)));
        const angles = vector(transform.rotation, [0, 0, 0]).map(value => value * DEG);
        result = multiply(result, multiply(multiply(rotation('x', angles[0]), rotation('y', angles[1])), rotation('z', angles[2])));
        result = multiply(result, scaleMatrix(vector(transform.scale, [1, 1, 1])));
      }
      const center = vector(pose.center, centered ? [.5, .5, .5] : [0, 0, 0]);
      return multiply(result, translate(center.map(value => -value)));
    }

    function normalMatrix(matrix) {
      const a = matrix[0], b = matrix[4], c = matrix[8], d = matrix[1], e = matrix[5], f = matrix[9], g = matrix[2], h = matrix[6], i = matrix[10];
      const determinant = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
      if (Math.abs(determinant) < 1e-12) return new Float32Array([1, 0, 0, 0, 1, 0, 0, 0, 1]);
      return new Float32Array([e * i - f * h, c * h - b * i, b * f - c * e,
        f * g - d * i, a * i - c * g, c * d - a * f,
        d * h - e * g, b * g - a * h, a * e - b * d].map(value => value / determinant));
    }

    function begin(view = {}) {
      entries.length = 0;
      for (const key of Object.keys(stats)) stats[key] = 0;
      camera = {...view};
      camera.width = Math.max(1, finite(view.width, canvas.clientWidth || 1)); camera.height = Math.max(1, finite(view.height, canvas.clientHeight || 1));
      camera.dpr = clamp(finite(view.dpr, global.devicePixelRatio || 1), 1, 3);
      camera.angle = finite(view.angle, -.76); camera.elevation = finite(view.elevation, .48); camera.scale = finite(view.scale, 50);
      camera.midX = finite(view.midX, view.center?.[0] || 0); camera.midZ = finite(view.midZ, view.center?.[2] || 0);
      camera.centerY = finite(view.center?.[1], .65); camera.cx = finite(view.cx, view.screen?.[0] ?? camera.width * .49); camera.cy = finite(view.cy, view.screen?.[1] ?? camera.height * .54);
      const c = Math.cos(camera.angle), s = Math.sin(camera.angle), ce = Math.cos(camera.elevation), se = Math.sin(camera.elevation);
      const xScale = 2 * camera.scale / camera.width, yScale = 2 * camera.scale / camera.height, far = Math.max(64, 12 * camera.width / Math.max(.1, camera.scale));
      projection = new Float32Array([
        xScale * c, -yScale * se * s, -ce * s / far, 0,
        0, yScale * ce, -se / far, 0,
        -xScale * s, -yScale * se * c, -ce * c / far, 0,
        2 * camera.cx / camera.width - 1 + xScale * (-camera.midX * c + camera.midZ * s),
        1 - 2 * camera.cy / camera.height + yScale * (se * (camera.midX * s + camera.midZ * c) - camera.centerY * ce),
        ce * (camera.midX * s + camera.midZ * c) / far, 1
      ]);
      if (!api.supported || lost || disposed) return false;
      const width = Math.round(camera.width * camera.dpr), height = Math.round(camera.height * camera.dpr);
      if (canvas.width !== width || canvas.height !== height) { canvas.width = width; canvas.height = height; }
      gl.viewport(0, 0, width, height); gl.clearColor(0, 0, 0, 0); gl.depthMask(true); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      return true;
    }

    function project(point) {
      const c = Math.cos(camera.angle), s = Math.sin(camera.angle), ce = Math.cos(camera.elevation), se = Math.sin(camera.elevation);
      const x = point[0] - camera.midX, z = point[2] - camera.midZ, rx = x * c - z * s, rz = x * s + z * c;
      return [camera.cx + rx * camera.scale, camera.cy + (rz * se - (point[1] - camera.centerY) * ce) * camera.scale, rz * ce + point[1] * se];
    }

    function model(id, pose = {}) {
      if (!api.supported || lost || disposed) return false;
      const mesh = geometry(id);
      if (!mesh?.groups.length) { missing.add(id); return false; }
      const matrix = poseMatrix(pose, mesh.model), tint = color(pose.tint || pose.color);
      tint[3] *= clamp(finite(pose.opacity, 1), 0, 1);
      const midpoint = transformPoint(matrix, [.5, .5, .5]);
      const depth = project(pose.transform ? pose.transform(midpoint) : midpoint)[2];
      for (const group of mesh.groups) {
        const materialTint = [...tint], specific = pose.tints?.[group.tintIndex];
        if (specific != null) { const chosen = color(specific); for (let i = 0; i < 4; i++) materialTint[i] *= chosen[i]; }
        entries.push({group, matrix, tint: materialTint, tick: finite(pose.timeTick ?? pose.tick, 0), transform: pose.transform, depth,
          translucent: group.translucent || materialTint[3] < 1});
      }
      stats.models++;
      return true;
    }

    function cube(at, size = 1, tint = '#ffffff', transform) {
      if (!api.supported || lost || disposed) return false;
      let mesh = meshes.get('@cube');
      if (!mesh) {
        const groups = new Map();
        for (const points of Object.values(FACE_POINTS)) addQuad(groups, points, [0, 0, 16, 16], '@white');
        const group = [...groups.values()][0]; group.values = new Float32Array(group.values); group.count = group.values.length / STRIDE; group.buffer = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, group.buffer); gl.bufferData(gl.ARRAY_BUFFER, group.values, gl.STATIC_DRAW);
        mesh = {groups: [group]}; meshes.set('@cube', mesh);
      }
      const scale = typeof size === 'number' ? [size, size, size] : vector(size, [1, 1, 1]);
      const matrix = poseMatrix({position: at, scale, center: [0, 0, 0]}, {}, false), chosen = color(tint);
      const midpoint = at.map((value, i) => value + scale[i] / 2);
      entries.push({group: mesh.groups[0], matrix, tint: chosen, tick: 0, transform,
        depth: project(transform ? transform(midpoint) : midpoint)[2], translucent: chosen[3] < 1});
      stats.cubes++;
      return true;
    }

    function block(id, at, size = 1, transform, pose = {}) {
      const key = String(id).replace(/\[.*$/, '');
      const normalized = key.includes(':block/') ? key : key.includes(':') ? key.replace(':', ':block/') : 'minecraft:block/' + key;
      const scale = typeof size === 'number' ? [size, size, size] : vector(size, [1, 1, 1]);
      return model(normalized, {...pose, position: at.map((value, i) => value + scale[i] / 2), scale, transform});
    }

    function floor(id, options = {}) {
      if (!api.supported || lost || disposed) return false;
      const key = String(id).replace(/\[.*$/, '');
      const normalized = key.includes(':block/') ? key : key.includes(':') ? key.replace(':', ':block/') : 'minecraft:block/' + key;
      const source = resolveModel(normalized);
      const top = source?.elements?.find(element => element.faces?.up)?.faces.up;
      const material = top && textureKey(source, top.texture);
      if (!material || !images.has(material)) { missing.add(normalized); return false; }
      const half = Math.ceil(clamp(finite(options.halfSize, 12), 1, 24)), span = half * 2;
      const uv = top.uv || [0, 0, 16, 16], signature = images.get(material).loaded ? '1' : '0';
      const cacheKey = '@floor/' + normalized + '/' + half;
      let mesh = meshes.get(cacheKey);
      if (mesh?.signature !== signature) {
        if (mesh) for (const group of mesh.groups) gl.deleteBuffer(group.buffer);
        const groups = new Map(), translucent = faceTranslucent(material, uv);
        // One cached top-face batch keeps the practice field to at most 4,608 triangles.
        for (let x = 0; x < span; x++) for (let z = 0; z < span; z++) {
          addQuad(groups, [[x, 0, z], [x, 0, z + 1], [x + 1, 0, z + 1], [x + 1, 0, z]], uv,
            material, true, finite(top.tintindex, -1), translucent, top.rotation || 0);
        }
        mesh = {signature, groups: [...groups.values()].map(group => ({...group, values: new Float32Array(group.values), buffer: gl.createBuffer()}))};
        for (const group of mesh.groups) {
          group.count = group.values.length / STRIDE;
          gl.bindBuffer(gl.ARRAY_BUFFER, group.buffer); gl.bufferData(gl.ARRAY_BUFFER, group.values, gl.STATIC_DRAW);
        }
        meshes.set(cacheKey, mesh);
      }
      const center = vector(options.center, [0, 0]), y = finite(options.y, 0);
      const position = [Math.floor(center[0]) - half, y, Math.floor(center[1]) - half];
      const matrix = translate(position), tint = color(options.tint || options.color);
      const depth = project([position[0] + half, y, position[2] + half])[2];
      for (const group of mesh.groups) entries.push({group, matrix, tint, tick: finite(options.timeTick ?? options.tick, 0), depth,
        translucent: group.translucent || tint[3] < 1});
      stats.floors++;
      return true;
    }

    function sprite(key, at, size = 1, tint = '#ffffff', turn = 0, tick = 0) {
      if (!api.supported || lost || disposed) return false;
      const dimensions = typeof size === 'number' ? [size, size] : vector(size, [1, 1]);
      const c = Math.cos(camera.angle), s = Math.sin(camera.angle), ce = Math.cos(camera.elevation), se = Math.sin(camera.elevation), ca = Math.cos(turn), sa = Math.sin(turn);
      const right = [c, 0, -s], up = [-s * se, ce, -c * se];
      const points = [[-1, 1], [-1, -1], [1, -1], [1, 1]].map(([x, y]) => {
        const dx = x * dimensions[0] / 2, dy = y * dimensions[1] / 2;
        return at.map((value, i) => value + right[i] * (dx * ca - dy * sa) + up[i] * (dx * sa + dy * ca));
      });
      const groups = new Map(); addQuad(groups, points, [0, 0, 16, 16], key, false, -1, true);
      const group = [...groups.values()][0]; group.values = new Float32Array(group.values); group.count = 6;
      entries.push({group, matrix: identity(), tint: color(tint), tick, depth: project(at)[2], translucent: true, dynamic: true});
      stats.sprites++;
      return true;
    }

    function line(points, tint = '#ffffff', width = 1) {
      if (!api.supported || lost || disposed || points.length < 2) return false;
      const values = [];
      for (let i = 1; i < points.length; i++) {
        for (const point of [points[i - 1], points[i]]) values.push(...point, 0, 1, 0, 0, 0, 0);
      }
      const chosen = color(tint), group = {texture: '@white', values: new Float32Array(values), count: values.length / STRIDE, primitive: gl.LINES};
      entries.push({group, matrix: identity(), tint: chosen, tick: 0, depth: project(points[0])[2], translucent: chosen[3] < 1, dynamic: true, width});
      return true;
    }

    function animation(key, tick) {
      const record = images.get(key), meta = assets.textureMeta?.[key], count = frameCount(key, record);
      const settings = meta?.animation || {}, duration = Math.max(1, finite(settings.frametime, 1));
      const sequence = Array.isArray(settings.frames) && settings.frames.length ? settings.frames.map(frame => typeof frame === 'number'
        ? {index: clamp(frame, 0, count - 1), time: duration}
        : {index: clamp(finite(frame.index, 0), 0, count - 1), time: Math.max(1, finite(frame.time, duration))})
        : Array.from({length: count}, (_, index) => ({index, time: duration}));
      let time = Math.max(0, tick) % sequence.reduce((sum, frame) => sum + frame.time, 0);
      let index = 0;
      while (index < sequence.length - 1 && time >= sequence[index].time) time -= sequence[index++].time;
      return {frame: sequence[index].index, count, next: sequence[(index + 1) % sequence.length].index, blend: settings.interpolate ? time / sequence[index].time : 0};
    }

    function transformedValues(entry) {
      const values = new Float32Array(entry.group.values), matrix = entry.matrix;
      for (let i = 0; i < values.length; i += STRIDE * 3) {
        const triangle = [];
        for (let vertex = 0; vertex < 3; vertex++) {
          const offset = i + vertex * STRIDE, point = transformPoint(matrix, [...values.slice(offset, offset + 3)]);
          triangle.push(entry.transform ? entry.transform(point) : point);
        }
        const normal = normalOf(...triangle);
        for (let vertex = 0; vertex < 3; vertex++) values.set([...triangle[vertex], ...normal], i + vertex * STRIDE);
      }
      return values;
    }

    function draw(entry) {
      const material = texture(entry.group.texture);
      if (!material) return;
      let matrix = entry.matrix;
      if (entry.dynamic || entry.transform) {
        gl.bindBuffer(gl.ARRAY_BUFFER, dynamicBuffer);
        gl.bufferData(gl.ARRAY_BUFFER, entry.transform ? transformedValues(entry) : entry.group.values, gl.DYNAMIC_DRAW);
        if (entry.transform) matrix = identity();
      } else gl.bindBuffer(gl.ARRAY_BUFFER, entry.group.buffer);
      for (const [name, count, offset] of [['Position', 3, 0], ['Normal', 3, 3], ['UV', 2, 6], ['Shade', 1, 8]]) {
        gl.enableVertexAttribArray(attributes[name]); gl.vertexAttribPointer(attributes[name], count, gl.FLOAT, false, STRIDE * 4, offset * 4);
      }
      gl.uniformMatrix4fv(uniforms.Model, false, matrix); gl.uniformMatrix3fv(uniforms.Normal, false, normalMatrix(matrix));
      gl.uniform4fv(uniforms.Tint, entry.tint);
      const frame = animation(entry.group.texture, entry.tick);
      gl.uniform3f(uniforms.Frame, frame.frame, frame.count, frame.blend); gl.uniform1f(uniforms.NextFrame, frame.next);
      gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, material);
      if (entry.width) gl.lineWidth(entry.width);
      gl.drawArrays(entry.group.primitive || gl.TRIANGLES, 0, entry.group.count);
      stats.drawCalls++;
      if (!entry.group.primitive) stats.triangles += entry.group.count / 3;
    }

    function end() {
      if (!api.supported || lost || disposed) return false;
      gl.useProgram(program); gl.uniformMatrix4fv(uniforms.Projection, false, projection); gl.uniform1i(uniforms.Texture, 0);
      gl.disable(gl.BLEND); gl.depthMask(true);
      for (const entry of entries) if (!entry.translucent) draw(entry);
      gl.enable(gl.BLEND); gl.depthMask(false);
      for (const entry of entries.filter(value => value.translucent).sort((a, b) => a.depth - b.depth)) draw(entry);
      gl.depthMask(true);
      return true;
    }

    function releaseResources() {
      for (const mesh of meshes.values()) for (const group of mesh.groups) if (group.buffer) gl.deleteBuffer(group.buffer);
      meshes.clear();
      for (const record of images.values()) { if (record.texture) gl.deleteTexture(record.texture); record.texture = null; }
      if (whiteTexture) gl.deleteTexture(whiteTexture);
      if (dynamicBuffer) gl.deleteBuffer(dynamicBuffer);
      if (program) gl.deleteProgram(program);
    }

    function onLost(event) { event.preventDefault(); lost = true; api.supported = false; api.error = 'The graphics context was lost.'; }
    function onRestored() {
      if (disposed) return;
      try { releaseResources(); initialize(); } catch (error) { api.supported = false; api.error = error.message; }
    }

    function dispose() {
      disposed = true; api.supported = false; entries.length = 0;
      canvas.removeEventListener('webglcontextlost', onLost); canvas.removeEventListener('webglcontextrestored', onRestored);
      if (gl && !lost) releaseResources();
      for (const record of images.values()) { record.image.onload = null; record.image.onerror = null; }
      images.clear();
    }

    try {
      gl = canvas.getContext('webgl', {alpha: true, antialias: true, premultipliedAlpha: true});
      if (!gl) { api.error = 'WebGL is not available; use the schematic preview.'; return api; }
      initialize();
      canvas.addEventListener('webglcontextlost', onLost); canvas.addEventListener('webglcontextrestored', onRestored);
      api.ready = Promise.all(Object.entries(assets.textures || {}).map(([key, source]) => loadImage(key, source)));
    } catch (error) { api.supported = false; api.error = error.message; }
    return api;
  }

  global.MobGameRenderer = {version: 1, create, weaponFrame};
})(typeof window === 'object' ? window : globalThis);
