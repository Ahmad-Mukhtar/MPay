package com.meowpay.mapper;

import com.meowpay.dto.response.ActivityItem;
import com.meowpay.dto.response.ActivityType;
import com.meowpay.entity.TransferStatus;
import com.meowpay.repository.projection.TopUpActivityRow;
import com.meowpay.repository.projection.TransferActivityRow;
import com.meowpay.repository.projection.WithdrawalActivityRow;

public final class ActivityMapper {

    private ActivityMapper() {
    }

    public static ActivityItem fromTransfer(TransferActivityRow row) {
        return new ActivityItem(ActivityType.TRANSFER, row.id(), row.fromCatId(), row.fromCatName(),
                row.toCatId(), row.toCatName(), row.amount(), row.status(), row.failureCode(), row.createdAt());
    }

    public static ActivityItem fromTopUp(TopUpActivityRow row) {
        return new ActivityItem(ActivityType.TOP_UP, row.id(), null, null,
                row.catId(), row.catName(), row.amount(), TransferStatus.COMPLETED, null, row.createdAt());
    }

    public static ActivityItem fromWithdrawal(WithdrawalActivityRow row) {
        return new ActivityItem(ActivityType.WITHDRAWAL, row.id(), row.catId(), row.catName(),
                null, null, row.amount(), row.status(), row.failureCode(), row.createdAt());
    }
}
