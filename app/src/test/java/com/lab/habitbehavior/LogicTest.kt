package com.lab.habitbehavior

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun at(h: Int, m: Int = 0, s: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, 9, 19, h, m, s) }.timeInMillis
    private fun run(vararg e: RawEvent, end: Long = at(23)) = UsageAggregator.aggregate(e.toList(), end)
    private fun on(p: String, t: Long) = RawEvent(p, true, t)
    private fun off(p: String, t: Long) = RawEvent(p, false, t)

    // FR-04
    @Test fun points_match_all_14_answers() {
        val rows = res("dap_an_diem_ngay.csv").removePrefix("\uFEFF").trim().lines().drop(1)
        assertEquals(14, rows.size)
        rows.forEach { val c = it.trim().split(",")
            assertEquals(c[0], c[3].toInt(), PointCalculator.computePoints(c[1].toInt(), c[2].toInt())) }
    }
    @Test fun points_at_goal() = assertEquals(10, PointCalculator.computePoints(220, 220))
    @Test fun points_over_goal() = assertEquals(0, PointCalculator.computePoints(221, 220))
    @Test fun points_invalid_goal() = assertEquals(0, PointCalculator.computePoints(0, 0))

    // FR-02
    @Test fun sums_sessions_of_one_app() =
        assertEquals(15, run(on("a", at(8)), off("a", at(8, 10)), on("a", at(9)), off("a", at(9, 5))).single().minutes)
    @Test fun splits_by_slot() =
        assertEquals(2, run(on("a", at(8)), off("a", at(8, 5)), on("a", at(19)), off("a", at(19, 5))).size)
    @Test fun drops_under_30_seconds() = assertTrue(run(on("a", at(8)), off("a", at(8, 0, 20))).isEmpty())
    @Test fun counts_open_session() = assertEquals(7, run(on("a", at(8)), end = at(8, 7)).single().minutes)
    @Test fun ignores_pause_without_resume() = assertTrue(run(off("a", at(8))).isEmpty())
    @Test fun slot_boundaries() = assertEquals(listOf("khuya", "sang", "chieu", "toi", "khuya"),
        listOf(5, 6, 12, 18, 23).map { UsageAggregator.slotOf(at(it)) })

    // FR-05, FR-06
    private fun days(n: Int, pkg: String = "com.lab.study", slot: String = "sang") =
        (19 until 19 + n).map { UsageLogEntity("2026-10-$it", pkg, pkg, slot, 100) }
    private fun scores(n: Int, points: Int = 11) =
        (19 until 19 + n).map { DailyScoreEntity("2026-10-$it", 100, points, "") }
    private fun suggest(l: List<UsageLogEntity>, s: List<DailyScoreEntity>) =
        EdgeDecisionTreeModel.generateSuggestion(l, s)

    @Test fun two_days_not_enough() = assertEquals(EdgeDecisionTreeModel.NOT_ENOUGH,
        suggest(SampleData.parse(res("su_dung_2_ngay_chua_du.csv")), emptyList()))
    @Test fun sample_14_days_parses() = assertEquals(14, SampleData.parse(res("su_dung_14_ngay.csv")).map { it.date }.distinct().size)
    @Test fun good_habit() = assertEquals(EdgeDecisionTreeModel.SENTENCES[0], suggest(days(3), scores(3)))
    @Test fun late_night() = assertEquals(EdgeDecisionTreeModel.SENTENCES[1], suggest(days(3, slot = "khuya"), scores(3)))
    @Test fun social_heavy() = assertEquals(EdgeDecisionTreeModel.SENTENCES[2], suggest(days(3, "com.lab.social"), scores(3)))
    @Test fun weekend_heavy() {   // 23/10 là thứ Sáu, 24/10 là thứ Bảy
        val s = listOf(DailyScoreEntity("2026-10-23", 100, 11, ""), DailyScoreEntity("2026-10-24", 200, 11, ""))
        assertEquals(EdgeDecisionTreeModel.SENTENCES[3], suggest(days(3), s))
    }
    @Test fun over_goal_streak() = assertEquals(EdgeDecisionTreeModel.SENTENCES[4], suggest(days(3), scores(3, 0)))
}
