package com.sumitujjwal.kosh.ui

import androidx.annotation.DrawableRes
import com.sumitujjwal.kosh.R
import com.sumitujjwal.kosh.domain.model.Category

@DrawableRes
fun categoryIconRes(categoryId: String?): Int = when (categoryId) {
    Category.FOOD.id -> R.drawable.ic_cat_food
    Category.GROCERIES.id -> R.drawable.ic_cat_groceries
    Category.TRAVEL.id -> R.drawable.ic_cat_travel
    Category.SHOPPING.id -> R.drawable.ic_cat_shopping
    Category.BILLS.id -> R.drawable.ic_cat_bills
    Category.HEALTH.id -> R.drawable.ic_cat_health
    Category.ENTERTAINMENT.id -> R.drawable.ic_cat_entertainment
    Category.PERSONAL_CARE.id -> R.drawable.ic_cat_personal
    Category.RENT.id -> R.drawable.ic_cat_rent
    Category.EDUCATION.id -> R.drawable.ic_cat_education
    Category.TRANSFER.id -> R.drawable.ic_cat_transfer
    Category.INCOME.id -> R.drawable.ic_cat_income
    Category.OTHER.id -> R.drawable.ic_cat_other
    else -> R.drawable.ic_cat_unknown
}
