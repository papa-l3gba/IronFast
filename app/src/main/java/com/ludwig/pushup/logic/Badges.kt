package com.ludwig.pushup.logic

import androidx.compose.ui.graphics.Color
import com.ludwig.pushup.data.AppData
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fmt
import kotlin.math.floor
import kotlin.math.min

enum class Tier(val light: Color, val dark: Color) {
    Bronze(Color(0xFFE0915A), Color(0xFF7A3F1C)),
    Silver(Color(0xFFDFE6EE), Color(0xFF6B7684)),
    Gold(Color(0xFFFFD84F), Color(0xFFA0700C)),
    Fast(Color(0xFF4ADE80), Color(0xFF166534)),
}

enum class BadgeIcon { Star, Flame, Bolt, Cal, Crown, Apple, Moon, Heart, Dumb }

/** progress returns (have, need) */
class Badge(val id: String, val name: String, val how: String, val icon: BadgeIcon, val tier: Tier, val progress: (AppData) -> Pair<Long, Long>)

object Badges {
    private fun fastMaxH(d: AppData): Long = floor(Fmt.hours(d.fast.live.maxOfOrNull { it.length } ?: 0)).toLong()
    private fun act(d: AppData) = Stats.activeDays(d)

    val all: List<Badge> = listOf(
        Badge("w1", "First workout", "Finish your first workout", BadgeIcon.Star, Tier.Bronze) { min(1, act(it).size).toLong() to 1 },
        Badge("s3", "3 days straight", "Work out 3 days in a row", BadgeIcon.Flame, Tier.Bronze) { Stats.longestRun(act(it)).toLong() to 3 },
        Badge("s7", "1 week straight", "Work out 7 days in a row", BadgeIcon.Flame, Tier.Silver) { Stats.longestRun(act(it)).toLong() to 7 },
        Badge("s30", "1 month straight", "Work out 30 days in a row", BadgeIcon.Flame, Tier.Gold) { Stats.longestRun(act(it)).toLong() to 30 },
        Badge("d10", "10 workout days", "Work out on 10 different days", BadgeIcon.Cal, Tier.Bronze) { act(it).size.toLong() to 10 },
        Badge("d50", "50 workout days", "Work out on 50 different days", BadgeIcon.Cal, Tier.Silver) { act(it).size.toLong() to 50 },
        Badge("d100", "100 workout days", "Work out on 100 different days", BadgeIcon.Crown, Tier.Gold) { act(it).size.toLong() to 100 },
        Badge("r100", "100 reps", "Do 100 reps in total", BadgeIcon.Bolt, Tier.Bronze) { it.allReps() to 100 },
        Badge("r1k", "1,000 reps", "Do 1,000 reps in total", BadgeIcon.Bolt, Tier.Silver) { it.allReps() to 1000 },
        Badge("r10k", "10,000 reps", "Do 10,000 reps in total", BadgeIcon.Bolt, Tier.Gold) { it.allReps() to 10000 },
        Badge("all3", "All-rounder", "Do 3 different exercises", BadgeIcon.Dumb, Tier.Silver) { d -> d.exercises.count { d.totalReps(it.id) > 0 }.toLong() to 3 },
        Badge("f1", "First fast", "Finish your first fast", BadgeIcon.Apple, Tier.Fast) { min(1, it.fast.live.size).toLong() to 1 },
        Badge("f16", "16 hour fast", "Fast for 16 hours", BadgeIcon.Moon, Tier.Fast) { fastMaxH(it) to 16 },
        Badge("f24", "24 hour fast", "Fast for a full day", BadgeIcon.Moon, Tier.Fast) { fastMaxH(it) to 24 },
        Badge("f72", "3 day fast", "Fast for 3 days", BadgeIcon.Crown, Tier.Fast) { fastMaxH(it) to 72 },
        Badge("fs7", "Fasting week", "Reach your fast goal 7 days in a row", BadgeIcon.Heart, Tier.Fast) { d ->
            Stats.longestRun(d.fast.live.filter { it.reachedGoal }.map { Day.keyOf(it.e) }.toSortedSet().toList()).toLong() to 7
        },
    )

    fun byId(id: String): Badge? = all.firstOrNull { it.id == id }

    /** Badges reached but not yet given. */
    fun newlyEarned(d: AppData): List<Badge> = all.filter { b ->
        d.badges[b.id] == null && runCatching { val (h, n) = b.progress(d); h >= n }.getOrDefault(false)
    }
}
