// Génère une animation de Mora avec Runway (Kling 3.0 Pro). Chaque appel est payant.
// La même image sert de début et de fin, pour une boucle sans saut.
// L'image de départ est art/poses/<humeur>.jpg si elle existe, sinon art/mora-reference.jpg.
//
// Créer une pose à partir de la référence : node tools/generate_animation.js <humeur> --pose "<description>"
// Usage : node tools/generate_animation.js <humeur> "<mouvement en anglais>"
// La clé est lue dans la variable d'environnement RUNWAYML_API_SECRET.
// Reprendre une génération déjà payée : node tools/generate_animation.js <humeur> --task <id>
const fs = require('fs');
const path = require('path');

const API = 'https://api.dev.runwayml.com/v1';
const root = path.join(__dirname, '..');
const [mood, motion, taskId] = process.argv.slice(2);
const secret = process.env.RUNWAYML_API_SECRET;
if (!secret) throw new Error('RUNWAYML_API_SECRET manquante');
if (!/^[a-z_]+$/.test(mood || '') || !motion) throw new Error('usage : <humeur> "<mouvement>"');

const headers = {
  Authorization: `Bearer ${secret}`,
  'X-Runway-Version': '2024-11-06',
  'Content-Type': 'application/json',
};

async function call(url, options) {
  const response = await fetch(url, { headers, ...options });
  const body = await response.text();
  if (!response.ok) throw new Error(`${response.status} ${body}`);
  return JSON.parse(body);
}

const reference = path.join(root, 'art', 'mora-reference.jpg');
const posePath = path.join(root, 'art', 'poses', `${mood}.jpg`);
const dataUri = (file) => `data:image/jpeg;base64,${fs.readFileSync(file).toString('base64')}`;

async function pose(description) {
  const task = await call(`${API}/text_to_image`, {
    method: 'POST',
    body: JSON.stringify({
      model: 'gemini_image3_pro',
      ratio: '2048:2048',
      referenceImages: [{ uri: dataUri(reference) }],
      promptText: 'Redraw the SAME character as the reference image: same face, eyes, hairstyle, ' +
        'horns, outfit, colors and clean 2D anime art style. New pose: ' + description + '. ' +
        'Square image, character centered and large, entirely inside the frame with a small margin, ' +
        'five fingers on each hand. Perfectly flat uniform chroma green #00FF00 background, ' +
        'no shadow, no floor, no text, no green on the character.',
    }),
  });
  console.log('tâche', task.id, 'coût estimé', task.estimatedCost?.credits);
  return task.id;
}

async function start() {
  const uri = dataUri(fs.existsSync(posePath) ? posePath : reference);
  const task = await call(`${API}/image_to_video`, {
    method: 'POST',
    body: JSON.stringify({
      model: 'kling3.0_pro',
      promptImage: [{ uri, position: 'first' }, { uri, position: 'last' }],
      promptText: `${motion}. The same anime girl, identical face and outfit, 2D anime style with ` +
        'clean line art. Static locked camera, no zoom, no pan. She stays centered. ' +
        'The background stays perfectly flat uniform chroma green, no shadows, no effects. ' +
        'Seamless loop, she returns to the starting pose.',
      ratio: '1440:1440',
      duration: 5,
      audio: false,
    }),
  });
  console.log('tâche', task.id, 'coût estimé', task.estimatedCost?.credits);
  return task.id;
}

(async () => {
  const isPose = motion === '--pose';
  const id = isPose ? await pose(taskId) : motion === '--task' ? taskId : await start();
  for (;;) {
    await new Promise((resolve) => setTimeout(resolve, 10000));
    const task = await call(`${API}/tasks/${id}`);
    if (task.status === 'FAILED' || task.status === 'CANCELLED') {
      throw new Error(`${task.status} ${task.failureCode || ''} ${task.failure || ''}`);
    }
    if (task.status !== 'SUCCEEDED') continue;
    const output = await fetch(task.output[0]);
    if (!output.ok) throw new Error(`téléchargement ${output.status} : ${task.output[0]}`);
    // Une pose est enregistrée brute : la convertir en JPEG sous le nom posePath.
    const target = isPose
      ? path.join(root, 'art', 'poses', `${mood}.png`)
      : path.join(root, 'art', 'videos', `${mood}.mp4`);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, Buffer.from(await output.arrayBuffer()));
    console.log('enregistrée', target);
    return;
  }
})().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
