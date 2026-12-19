package com.deathfrog.mctradepost.api.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

public class TraceUtils {

    public static final String TRACE_NONE =             "none";
    public static final String TRACE_BURNOUT =          "burnout";
    public static final String TRACE_SHOPKEEPER =       "shopkeeper";
    public static final String TRACE_AUTOMINT =         "automint"; 
    public static final String TRACE_SHOPPER =          "shopper";
    public static final String TRACE_RECYCLING =        "recycling";
    public static final String TRACE_RECYCLING_RECIPE = "recyclingrecipe";
    public static final String TRACE_STATION =          "station";
    public static final String TRACE_GUESTSERVICES =    "guestservices";
    public static final String TRACE_ANIMALTRAINER =    "animaltrainer";
    public static final String TRACE_PETASSIGNMENT =    "petassignment";
    public static final String TRACE_PETACTIVEGOAL =    "petactivegoal";
    public static final String TRACE_PETSCAVENGEGOALS = "petscavengegoals";
    public static final String TRACE_PETOTHERGOALS =    "petothergoals";
    public static final String TRACE_PETHERDGOALS =     "petherdgoals";
    public static final String TRACE_OUTPOST =          "outpost";
    public static final String TRACE_CART =             "cart";
    public static final String TRACE_OUTPOST_REQUESTS = "outpostrequests";
    public static final String TRACE_STEWMELIER =       "stewmelier";
    public static final String TRACE_RAREFINDS =        "rarefinds";
    public static final String TRACE_TRACKPATH =        "trackpath";

    // Static setting to control whether we should execute the logging
    private static final Map<String, Boolean> TRACE_MAP = new HashMap<>();

    static
    {
        // A dedicated server's trace command cannot toggle the remote client's JVM.
        TRACE_MAP.put(TRACE_PETASSIGNMENT, Boolean.getBoolean("mctradepost.trace.petassignment"));
    }

    public static final Logger LOGGER = LogUtils.getLogger();


    /**
     * Allows for dynamic tracing control at runtime.
     * If the trace key has been set to true, the logging statement will be executed.
     * Otherwise, the method call does nothing.
     * @param traceKey the key to check in the TRACE_MAP
     * @param loggingStatement the code to execute if trace is turned on
     */
    public static void dynamicTrace(String traceKey, Runnable loggingStatement) 
    {
        if (Boolean.TRUE.equals(TRACE_MAP.get(traceKey))) 
        {
            try 
            {
                loggingStatement.run();
            } 
            catch (Throwable t) 
            {
                LOGGER.warn("Trace '{}' threw while logging; swallowing.", traceKey, t);
            }
        }
    }

    /**
     * Returns whether the given trace key is currently set to true in the TRACE_MAP.
     * This can be used to check whether tracing is currently enabled for a given key.
     * @param traceKey the key to check in the TRACE_MAP
     * @return true if the trace key is set to true, false otherwise
    */
    public static boolean isTracing(String traceKey) 
    {
        return Boolean.TRUE.equals(TRACE_MAP.get(traceKey));
    }

    /**
     * Allows for dynamic tracing control at runtime.
     * Sets the trace key to either true or false in the TRACE_MAP.
     * @param traceKey the key to set in the TRACE_MAP
     * @param traceSetting the value to set the key to
     */
    public static void setTrace(String traceKey, boolean traceSetting)
    {
        TRACE_MAP.put(traceKey, traceSetting);
    }

    /**
     * Retrieves a list of trace keys known to have
     * dynamic tracing associated with them.
     *
     * @return a list of strings representing the trace keys.
     */

    public static @Nonnull List<String> getTraceKeys() 
    {
        List<String> keys = new ArrayList<>();
        keys.add(TRACE_NONE);
        keys.add(TRACE_BURNOUT);
        keys.add(TRACE_SHOPKEEPER);
        keys.add(TRACE_AUTOMINT);
        keys.add(TRACE_SHOPPER);
        keys.add(TRACE_RECYCLING);
        keys.add(TRACE_RECYCLING_RECIPE);
        keys.add(TRACE_STATION);
        keys.add(TRACE_GUESTSERVICES);
        keys.add(TRACE_ANIMALTRAINER);
        keys.add(TRACE_PETASSIGNMENT);
        keys.add(TRACE_PETACTIVEGOAL);
        keys.add(TRACE_PETSCAVENGEGOALS);
        keys.add(TRACE_PETOTHERGOALS);
        keys.add(TRACE_PETHERDGOALS);
        keys.add(TRACE_OUTPOST);
        keys.add(TRACE_CART);
        keys.add(TRACE_OUTPOST_REQUESTS);
        keys.add(TRACE_STEWMELIER);
        keys.add(TRACE_RAREFINDS);
        keys.add(TRACE_TRACKPATH);

        return keys;
    }
}
