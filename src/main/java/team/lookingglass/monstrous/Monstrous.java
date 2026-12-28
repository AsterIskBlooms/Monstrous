package team.lookingglass.monstrous;

import net.fabricmc.api.ModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import team.lookingglass.monstrous.behavior.spider.SpiderSize;

public class Monstrous implements ModInitializer {
    public static final String MODID = "monstrous";
    public static final Logger LOGGER = LogManager.getLogger(MODID);

    @Override
    public void onInitialize() {
        SpiderSize.apply();
    }
}