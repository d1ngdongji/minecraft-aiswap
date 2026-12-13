package com.otto.djgun;

import java.util.Locale;
import net.minecraft.world.entity.EntityType;

final class SourceSearch {
    private SourceSearch() {}

    static boolean matches(EntityType<?> type, String query) {
        if (query.isEmpty()) return true;
        var id = EntityType.getKey(type);
        return id.toString().contains(query) || type.getDescription().getString().toLowerCase(Locale.ROOT).contains(query)
            || id.getNamespace().equals("minecraft") && aliases(id.getPath()).contains(query);
    }

    private static String aliases(String path) {
        return switch (path) {
            case "allay" -> "悦灵";
            case "armadillo" -> "犰狳";
            case "axolotl" -> "美西螈 六角恐龙";
            case "bat" -> "蝙蝠";
            case "bee" -> "蜜蜂";
            case "blaze" -> "烈焰人";
            case "bogged" -> "沼骸 沼泽骷髅";
            case "breeze" -> "旋风人";
            case "camel" -> "骆驼";
            case "camel_husk" -> "尸壳骆驼 僵尸骆驼";
            case "cat" -> "猫";
            case "cave_spider" -> "洞穴蜘蛛 毒蜘蛛";
            case "chicken" -> "鸡";
            case "cod" -> "鳕鱼";
            case "copper_golem" -> "铜傀儡";
            case "cow" -> "牛";
            case "creaking" -> "嘎枝";
            case "creeper" -> "苦力怕 爬行者";
            case "dolphin" -> "海豚";
            case "donkey" -> "驴";
            case "drowned" -> "溺尸 水僵尸";
            case "elder_guardian" -> "远古守卫者";
            case "enderman" -> "末影人 小黑";
            case "endermite" -> "末影螨";
            case "ender_dragon" -> "末影龙";
            case "evoker" -> "唤魔者";
            case "experience_orb" -> "经验球";
            case "eye_of_ender" -> "末影之眼";
            case "fox" -> "狐狸";
            case "frog" -> "青蛙";
            case "ghast" -> "恶魂";
            case "happy_ghast" -> "快乐恶魂";
            case "giant" -> "巨人";
            case "glow_squid" -> "发光鱿鱼";
            case "goat" -> "山羊";
            case "guardian" -> "守卫者";
            case "hoglin" -> "疣猪兽";
            case "horse" -> "马";
            case "husk" -> "尸壳 沙漠僵尸";
            case "illusioner" -> "幻术师";
            case "iron_golem" -> "铁傀儡";
            case "llama" -> "羊驼";
            case "magma_cube" -> "岩浆怪 熔岩史莱姆";
            case "mooshroom" -> "哞菇 蘑菇牛";
            case "mule" -> "骡子";
            case "nautilus" -> "鹦鹉螺";
            case "ocelot" -> "豹猫";
            case "panda" -> "熊猫";
            case "parched" -> "枯骸 沙漠骷髅";
            case "parrot" -> "鹦鹉";
            case "phantom" -> "幻翼";
            case "pig" -> "猪";
            case "piglin" -> "猪灵";
            case "piglin_brute" -> "猪灵蛮兵";
            case "pillager" -> "掠夺者";
            case "polar_bear" -> "北极熊";
            case "pufferfish" -> "河豚";
            case "rabbit" -> "兔子";
            case "ravager" -> "劫掠兽";
            case "salmon" -> "鲑鱼 三文鱼";
            case "sheep" -> "绵羊";
            case "shulker" -> "潜影贝";
            case "shulker_bullet" -> "潜影贝导弹";
            case "silverfish" -> "蠹虫";
            case "skeleton" -> "骷髅 小白";
            case "skeleton_horse" -> "骷髅马";
            case "slime" -> "史莱姆 黏液怪";
            case "sniffer" -> "嗅探兽";
            case "snow_golem" -> "雪傀儡 雪人";
            case "spider" -> "蜘蛛";
            case "squid" -> "鱿鱼";
            case "stray" -> "流浪者 冰骷髅";
            case "strider" -> "炽足兽";
            case "sulfur_cube" -> "硫磺立方 硫磺怪";
            case "tadpole" -> "蝌蚪";
            case "trader_llama" -> "行商羊驼";
            case "trident" -> "三叉戟";
            case "tropical_fish" -> "热带鱼";
            case "turtle" -> "海龟";
            case "vex" -> "恼鬼";
            case "villager" -> "村民";
            case "vindicator" -> "卫道士";
            case "wandering_trader" -> "流浪商人";
            case "warden" -> "监守者 循声守卫";
            case "witch" -> "女巫";
            case "wither" -> "凋灵";
            case "wither_skeleton" -> "凋灵骷髅";
            case "wolf" -> "狼 狗";
            case "zoglin" -> "僵尸疣猪兽";
            case "zombie" -> "僵尸";
            case "zombie_horse" -> "僵尸马";
            case "zombie_nautilus" -> "僵尸鹦鹉螺";
            case "zombie_villager" -> "僵尸村民";
            case "zombified_piglin" -> "僵尸猪灵 僵尸猪人";
            default -> "";
        };
    }
}
