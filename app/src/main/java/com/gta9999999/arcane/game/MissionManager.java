package com.gta9999999.arcane.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages the 6-mission fantasy open-world storyline.
 * Gradually unlocks all superpowers — or lets the player jump ahead with cheat "skip" / "skipall".
 */
public class MissionManager {
    private final List<Mission> missions = new ArrayList<>();
    private int currentMissionIndex = 0;
    private int currentStageIndex = 0;
    private int stageProgress = 0;
    private boolean freeRoam = false;
    private boolean waitingForSpawn = true;

    public MissionManager() {
        buildStoryline();
    }

    private void buildStoryline() {
        missions.clear();

        // Mission 1: Meet informant & eliminate corrupt guards -> unlocks SLEEP
        missions.add(new Mission(
                0,
                "Місія 1: Іскра бунту",
                "Ліра (Ім'я тіні)",
                "Ласкаво просимо в Аурелія-Сіті! Корумповані вартові тероризують Ринок Сонця. " +
                        "Твої сили не витрачають ману — спопели їх вогняними кулями і стрибками!",
                "Блискуче! За цю роботу дарую тобі чари Присипляння. " +
                        "Тепер ти зможеш тихо викрадати авто без шуму та поліції!",
                PowerType.SLEEP,
                new Mission.Stage[]{
                        new Mission.Stage(Mission.ObjectiveType.REACH_POINT,
                                "Дістанься до Ліри на площі", 1960f, 1800f, 1, null),
                        new Mission.Stage(Mission.ObjectiveType.ELIMINATE_TARGETS,
                                "Усунь 2 корумпованих вартових", 2160f, 1800f, 2, null)
                }
        ));

        // Mission 2: Silent magic hijack -> unlocks INVISIBILITY
        missions.add(new Mission(
                1,
                "Місія 2: Тихі колеса",
                "Старий Алан",
                "Бачиш смарагдове маго-купе [VIP-777] біля кварталу? Викради його ТИХО кнопкою «МАГІЯ», " +
                        "щоб свідки не підняли тривогу, і достав у Порт Тіней!",
                "Ідеально, жодного шуму! Ось тобі сила Невидимості — з нею поліція втратить твій слід.",
                PowerType.INVISIBILITY,
                new Mission.Stage[]{
                        new Mission.Stage(Mission.ObjectiveType.STEALTH_HIJACK,
                                "Тихо викради авто [VIP-777] (кнопка МАГІЯ)", 1440f, 1800f, 1, "VIP-777"),
                        new Mission.Stage(Mission.ObjectiveType.REACH_POINT,
                                "Достав авто в Порт Тіней", 1080f, 2880f, 1, null)
                }
        ));

        // Mission 3: Loud hijack & evade police using invisibility or disguise -> unlocks TELEKINESIS
        missions.add(new Mission(
                2,
                "Місія 3: Тінь у законі",
                "Ліра",
                "Магістрат тримає бронефургон [LAW-901] у центрі. Вирви його ГУЧНО або будь-яким способом, " +
                        "а потім скинь розшук: увімкни Невидимість або зміни образ у Крамниці!",
                "Варта залишилась у дурнях! Тримай Телекінез — тепер можеш притягувати й жбурляти авто силою думки.",
                PowerType.TELEKINESIS,
                new Mission.Stage[]{
                        new Mission.Stage(Mission.ObjectiveType.HIJACK_VEHICLE,
                                "Викради бронефургон [LAW-901]", 2520f, 1800f, 1, "LAW-901"),
                        new Mission.Stage(Mission.ObjectiveType.ESCAPE_POLICE,
                                "Втечи від поліції (Невидимість / Крамниця образів)", 1560f, 1290f, 1, null)
                }
        ));

        // Mission 4: Syndicate ambush at Crystal Tower -> unlocks SUPERSPEED
        missions.add(new Mission(
                3,
                "Місія 4: Гнів архімага",
                "Майстер Векс",
                "Синдикат оточив Кристальну вежу. Розбий 3 бійців Синдикату — вогонь, " +
                        "телекінез чи стрибки, твоя воля — і вирушай до парку!",
                "Шлях вільний! Відкрито Супершвидкість — переганяй будь-який патруль пішки.",
                PowerType.SUPERSPEED,
                new Mission.Stage[]{
                        new Mission.Stage(Mission.ObjectiveType.ELIMINATE_TARGETS,
                                "Знищ 3 бійців біля вежі", 1080f, 1080f, 3, null),
                        new Mission.Stage(Mission.ObjectiveType.REACH_POINT,
                                "Дістанься до Смарагдового парку", 2160f, 720f, 1, null)
                }
        ));

        // Mission 5: Grand heist + escape 3-star lockdown -> unlocks MIND_CONTROL
        missions.add(new Mission(
                4,
                "Місія 5: Вибуховий рейс",
                "Ліра",
                "По місту ганяє кур'єрський гіперкар [AET-999]. Забери його і вирвися з облави на 3 зірки! " +
                        "Не забудь: чим швидше сховаєш прикмети — тим легше зникнути.",
                "Неймовірно! Відкрито Контроль розуму — перетворюй копів на власних тілоохоронців!",
                PowerType.MIND_CONTROL,
                new Mission.Stage[]{
                        new Mission.Stage(Mission.ObjectiveType.HIJACK_VEHICLE,
                                "Викради гіперкар [AET-999]", 2520f, 2520f, 1, "AET-999"),
                        new Mission.Stage(Mission.ObjectiveType.ESCAPE_POLICE,
                                "Скинь 3-зірковий розшук", 2760f, 1560f, 1, null)
                }
        ));

        // Mission 6: Finale vs Inquisitor Boss -> unlocks METEOR_STORM + Free Roam
        missions.add(new Mission(
                5,
                "Місія 6: Корона хаосу",
                "Інквізитор",
                "Це твій останній крок, вигнанцю! На головній площі чекає мій загін. " +
                        "Покажи, на що здатна твоя нескінченна магія!",
                "Ти підкорив Аурелія-Сіті! Відкрито Метеоритний шторм та ВІЛЬНИЙ РЕЖИМ. " +
                        "Робіть у місті все, що забажаєте!",
                PowerType.METEOR_STORM,
                new Mission.Stage[]{
                        new Mission.Stage(Mission.ObjectiveType.ELIMINATE_TARGETS,
                                "Переможи Інквізитора та його варту", 1800f, 1800f, 4, null),
                        new Mission.Stage(Mission.ObjectiveType.ESCAPE_POLICE,
                                "Втечи від фінальної погоні", 840f, 2290f, 1, null)
                }
        ));
    }

    public void reset() {
        currentMissionIndex = 0;
        currentStageIndex = 0;
        stageProgress = 0;
        freeRoam = false;
        waitingForSpawn = true;
    }

    public boolean isFreeRoam() {
        return freeRoam;
    }

    public boolean needsSpawn() {
        return waitingForSpawn && !freeRoam;
    }

    public void markSpawned() {
        waitingForSpawn = false;
    }

    public Mission getCurrentMission() {
        if (freeRoam || currentMissionIndex >= missions.size()) return null;
        return missions.get(currentMissionIndex);
    }

    public Mission.Stage getCurrentStage() {
        Mission m = getCurrentMission();
        if (m == null || currentStageIndex >= m.stages.length) return null;
        return m.stages[currentStageIndex];
    }

    public int getCurrentMissionIndex() {
        return currentMissionIndex;
    }

    public int getTotalMissions() {
        return missions.size();
    }

    public int getStageProgress() {
        return stageProgress;
    }

    /**
     * Advances current stage progress. Returns:
     *  - null if mission continues
     *  - completed Mission if the whole mission just finished
     */
    public Mission advanceStageProgress(int delta, Player player) {
        Mission m = getCurrentMission();
        Mission.Stage s = getCurrentStage();
        if (m == null || s == null) return null;

        stageProgress += delta;
        if (stageProgress >= s.requiredCount) {
            stageProgress = 0;
            currentStageIndex++;
            if (currentStageIndex >= m.stages.length) {
                return finishCurrentMission(player);
            }
        }
        return null;
    }

    public Mission finishCurrentMission(Player player) {
        Mission m = getCurrentMission();
        if (m == null) return null;

        if (m.unlockReward != null) {
            player.unlockPower(m.unlockReward);
        }

        currentMissionIndex++;
        currentStageIndex = 0;
        stageProgress = 0;
        waitingForSpawn = true;

        if (currentMissionIndex >= missions.size()) {
            freeRoam = true;
        }
        return m;
    }

    /**
     * Cheat "skip": immediately completes the current mission (unlocking its reward power)
     * and moves on to the next one — or enters Free Roam if the final mission was completed.
     */
    public Mission skipCurrentMission(Player player) {
        if (freeRoam) return null;
        return finishCurrentMission(player);
    }

    /**
     * Cheat "skipall": immediately skips the entire storyline and enters Free Roam mode.
     */
    public void skipAllMissions() {
        currentMissionIndex = missions.size();
        currentStageIndex = 0;
        stageProgress = 0;
        freeRoam = true;
        waitingForSpawn = false;
    }

    public String getObjectiveHudText() {
        if (freeRoam) {
            return "ВІЛЬНИЙ РЕЖИМ • Хаос без обмежень!";
        }
        Mission.Stage s = getCurrentStage();
        if (s == null) return "ВІЛЬНИЙ РЕЖИМ";
        if (s.requiredCount > 1) {
            return s.description + " (" + stageProgress + "/" + s.requiredCount + ")";
        }
        return s.description;
    }
}
