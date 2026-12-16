import catBakery from '../assets/food/cat-bakery.jpg';
import catBeverages from '../assets/food/cat-beverages.jpg';
import catCookedMeals from '../assets/food/cat-cooked-meals.jpg';
import catDairy from '../assets/food/cat-dairy.jpg';
import catFruits from '../assets/food/cat-fruits.jpg';
import catPackaged from '../assets/food/cat-packaged.jpg';
import catVegetables from '../assets/food/cat-vegetables.jpg';
import communityRedistribution from '../assets/food/community-redistribution.jpg';
import heroFoodRescue from '../assets/backgrounds/food-rescue-hero.jpg';

export const HERO_FOOD_RESCUE_MEDIA = Object.freeze({
  src: heroFoodRescue,
  alt: 'Fresh artisan bread, colorful vegetables, citrus fruits, and a food donation crate arranged for surplus redistribution',
});

export const COMMUNITY_REDISTRIBUTION_MEDIA = Object.freeze({
  src: communityRedistribution,
  alt: 'Food rescue volunteers packing fresh vegetables, bread, and pantry crates in a sunlit community kitchen',
});

export const FOOD_CATEGORY_MEDIA = Object.freeze({
  COOKED_MEALS: {
    key: 'COOKED_MEALS',
    src: catCookedMeals,
    label: 'Cooked Meals',
    subtitle: 'Safe, portioned prepared trays from kitchens, caterers, and events.',
    alt: 'Category illustration: freshly prepared surplus meals packed in clean food trays',
  },
  BAKERY: {
    key: 'BAKERY',
    src: catBakery,
    label: 'Bakery & Bread',
    subtitle: 'Same-day sourdough loaves, rolls, and baked goods ready for pickup.',
    alt: 'Category illustration: fresh artisan bread loaves and rolls in bakery baskets',
  },
  FRUITS: {
    key: 'FRUITS',
    src: catFruits,
    label: 'Fresh Fruits',
    subtitle: 'Seasonal orchard apples, citrus, bananas, pears, and berries.',
    alt: 'Category illustration: fresh orchard fruits packed in wooden crates and baskets',
  },
  VEGETABLES: {
    key: 'VEGETABLES',
    src: catVegetables,
    label: 'Fresh Vegetables',
    subtitle: 'Crisp carrots, leafy greens, heirloom tomatoes, peppers, and herbs.',
    alt: 'Category illustration: fresh organic vegetables arranged in a wooden produce crate',
  },
  DAIRY: {
    key: 'DAIRY',
    src: catDairy,
    label: 'Dairy Products',
    subtitle: 'Chilled milk, yogurt, butter, and parchment-wrapped farm cheese.',
    alt: 'Category illustration: chilled glass milk bottles, yogurt jars, butter, and cheese',
  },
  PACKAGED_FOOD: {
    key: 'PACKAGED_FOOD',
    src: catPackaged,
    label: 'Packaged Pantry',
    subtitle: 'Sealed dry grains, pasta jars, olive oil, and shelf-stable parcels.',
    alt: 'Category illustration: sealed pantry staples and grains inside a donation parcel box',
  },
  BEVERAGES: {
    key: 'BEVERAGES',
    src: catBeverages,
    label: 'Beverages',
    subtitle: 'Sealed juices, coconut water, herbal teas, and hydration carafes.',
    alt: 'Category illustration: sealed glass bottles of fresh juices and water carafes',
  },
  OTHER: {
    key: 'OTHER',
    src: heroFoodRescue,
    label: 'Mixed Surplus',
    subtitle: 'Assorted surplus food crates and mixed community food baskets.',
    alt: 'Category illustration: assorted fresh produce, bread, and food rescue crate',
  },
});

export const FEATURED_FOOD_CATEGORIES = Object.freeze([
  FOOD_CATEGORY_MEDIA.VEGETABLES,
  FOOD_CATEGORY_MEDIA.FRUITS,
  FOOD_CATEGORY_MEDIA.COOKED_MEALS,
  FOOD_CATEGORY_MEDIA.BAKERY,
  FOOD_CATEGORY_MEDIA.DAIRY,
  FOOD_CATEGORY_MEDIA.PACKAGED_FOOD,
  FOOD_CATEGORY_MEDIA.BEVERAGES,
  FOOD_CATEGORY_MEDIA.OTHER,
]);

/**
 * Resolves a local representative category photograph for a backend FoodCategory value.
 */
export function getFoodCategoryMedia(foodCategory) {
  return FOOD_CATEGORY_MEDIA[foodCategory] || FOOD_CATEGORY_MEDIA.OTHER;
}
