// Run only in a disposable offline-mode test world. ArenaController must be OP.
// The script changes the ArenaTrial test account's inventory, permissions and hero selection.
const assert = require('node:assert/strict');
const { inspect } = require('node:util');
const { setTimeout: wait } = require('node:timers/promises');
const mineflayer = require('mineflayer');

const port = Number(process.env.MOB_QA_PORT || 25570);
const mode = process.env.MOB_QA_MODE || 'shop';
assert(['shop', 'standalone'].includes(mode), 'MOB_QA_MODE must be shop or standalone');

const fixtures = new Map([
    [0, ['stone', 5]], [1, ['iron_ingot', 4]], [2, ['gold_ingot', 3]],
    [3, ['bread', 2]], [4, ['torch', 17]], [5, ['oak_log', 6]],
    [7, ['diamond', 3]], [8, ['emerald', 2]],
]);

function metadata(item) {
    return inspect(item?.components, { depth: 28 });
}

function hotbar(player, slot) {
    return player.inventory.slots[36 + slot];
}

async function connect(username) {
    const player = mineflayer.createBot({
        host: '127.0.0.1', port, username, auth: 'offline',
        version: '1.21.4', viewDistance: 'tiny',
    });
    player.lines = [];
    player.on('messagestr', (message, position) => {
        if (position !== 'game_info') player.lines.push(message);
    });
    player.on('error', error => console.error(username, error.message));
    await new Promise((resolve, reject) => {
        const timer = setTimeout(() => reject(new Error(`${username} spawn timeout`)), 15000);
        player.once('spawn', () => { clearTimeout(timer); resolve(); });
        player.once('end', reason => { clearTimeout(timer); reject(new Error(String(reason))); });
    });
    await wait(400);
    return player;
}

async function command(player, text, delay = 300) {
    const start = player.lines.length;
    player.chat('/' + text);
    await wait(delay);
    return player.lines.slice(start).join(' | ');
}

async function click(player, slot) {
    await player.clickWindow(slot, 0, 0);
    await wait(300);
}

async function choose(player, heroName) {
    await command(player, 'mobcore selector');
    if (!player.currentWindow) await command(player, 'mobcore selector');
    assert(player.currentWindow, 'hero index must open');
    const portrait = player.currentWindow.slots.slice(0, 54)
        .find(item => item && metadata(item).includes(heroName));
    assert(portrait, `missing hero portrait ${heroName}`);
    await click(player, portrait.slot);
    await click(player, 49);
    assert(!player.currentWindow, `hero ${heroName} must equip`);
}

function assertFixtures(player) {
    for (const [slot, [name, count]] of fixtures) {
        const item = hotbar(player, slot);
        assert.equal(item?.name, name, `original item in slot ${slot + 1}`);
        assert.equal(item?.count, count, `original count in slot ${slot + 1}`);
    }
}

function assertOperatorTools(player) {
    assert(metadata(hotbar(player, 7)).includes('晋阶徽印'), 'OP training token');
    assert(metadata(hotbar(player, 8)).includes('退出英雄'), 'OP leave token');
}

function countItems(player, name) {
    return player.inventory.slots.filter(item => item?.name === name)
        .reduce((count, item) => count + item.count, 0);
}

async function assertUnselected(player) {
    const status = await command(player, 'mobcore status');
    assert(!status.includes(' · 等级 '), 'revoked trial must have no combat profession');
    const cast = await command(player, 'mobcore cast 1');
    assert(!cast.includes('施放'), 'revoked trial must not cast');
    assertFixtures(player);
}

async function seed(controller, player) {
    await command(player, 'mobcore leave');
    await command(controller, 'fill -4 180 -4 4 180 4 stone');
    await command(controller, 'fill -4 181 -4 4 186 4 air');
    await command(controller, 'gamemode survival ' + player.username);
    await command(controller, 'clear ' + player.username);
    await command(controller, 'tp ' + player.username + ' 0.5 181 0.5');
    for (const [slot, [name, count]] of fixtures) {
        await command(controller, `item replace entity ${player.username} hotbar.${slot} with ${name} ${count}`);
    }
    assertFixtures(player);
}

async function purchase(controller, player, heroName) {
    await command(controller, `mobshop credit ${player.username} 1000`);
    await command(player, 'mobshop open lobby');
    const offer = player.currentWindow?.slots.slice(0, 45)
        .find(item => item && metadata(item).includes(heroName));
    assert(offer, `missing shop offer ${heroName}`);
    await click(player, offer.slot);
    assert(metadata(player.currentWindow?.slots[20]).includes('支付'), 'purchase confirmation');
    await click(player, 20);
}

async function level(player) {
    const status = await command(player, 'mobcore status');
    const match = status.match(/ · 等级 (\d+)/);
    assert(match, status);
    return Number(match[1]);
}

async function run(controller, getTrial, setTrial) {
    let player = getTrial();
    await seed(controller, player);
    await command(controller, 'op ' + player.username);
    await choose(player, '幻翼');
    assertOperatorTools(player);
    await command(controller, `item replace entity ${player.username} hotbar.1 with obsidian 7`, 500);
    await command(controller, 'gamerule keepInventory true');
    await command(controller, 'kill ' + player.username, 1700);
    assertOperatorTools(player);
    await command(controller, 'deop ' + player.username, 1600);
    await assertUnselected(player);
    assert.equal(countItems(player, 'obsidian'), 7, 'foreign inventory edit preserved through repair/death/revoke');
    console.log('ONLINE DEOP: trial revoked, all original hotbar stacks restored');

    await command(controller, 'op ' + player.username);
    await choose(player, '幻翼');
    assertOperatorTools(player);
    const offlineName = player.username;
    player.quit();
    setTrial(null);
    await wait(500);
    await command(controller, 'deop ' + offlineName);
    player = await connect(offlineName);
    setTrial(player);
    await assertUnselected(player);
    console.log('OFFLINE DEOP: login restores original stacks without rearming the trial');

    if (mode === 'shop') {
        await purchase(controller, player, '幻翼');
        await command(player, 'mobshop equip phantom');
    } else {
        await command(controller, `mobcore assign ${player.username} phantom`);
    }
    assert.equal(await level(player), 1, 'permanent assignment/ownership starts at saved hero level');
    await command(controller, 'op ' + player.username);
    await command(player, 'mobcore hotbar');
    assertOperatorTools(player);
    const before = await level(player);
    player.setQuickBarSlot(7);
    await wait(150);
    player.activateItem();
    await wait(350);
    player.deactivateItem();
    assert(metadata(player.currentWindow?.slots[51]).includes('训练升级'), 'OP training panel opens');
    await command(controller, 'deop ' + player.username, 1500);
    if (player.currentWindow) await click(player, 51);
    assert.equal(await level(player), before, 'stale training panel cannot grant levels after deop');
    assert.equal(hotbar(player, 7)?.name, 'diamond');
    assert.equal(hotbar(player, 7)?.count, 3);
    assert.equal(hotbar(player, 8)?.name, 'emerald');
    assert.equal(hotbar(player, 8)?.count, 2);

    await command(controller, 'gamerule keepInventory true');
    await command(controller, 'kill ' + player.username, 1700);
    assert.equal(await level(player), before, 'permanent assignment/ownership survives respawn');
    await command(player, 'mobcore leave');
    assertFixtures(player);
    console.log(`${mode.toUpperCase()}: authorized hero survives deop/respawn, stale training denied, item escrow restored`);
    console.log('PERMISSION AND HOTBAR PASS');
}

(async () => {
    let controller, trial;
    try {
        controller = await connect('ArenaController');
        await command(controller, 'gamemode creative');
        trial = await connect('ArenaTrial');
        await run(controller, () => trial, next => { trial = next; });
    } catch (error) {
        console.error(error);
        process.exitCode = 1;
    } finally {
        controller?.quit();
        trial?.quit();
        setTimeout(() => process.exit(process.exitCode || 0), 500);
    }
})();
