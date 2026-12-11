package com.threadtrace.lot.domain;

import java.util.List;

/** Application event (Observer): published after events are recorded. shipmentRef is set for SHIP events. */
public record LotEventRecorded(String type, List<Long> lotIds, String shipmentRef) {
}
