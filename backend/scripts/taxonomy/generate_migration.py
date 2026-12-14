import argparse
import csv
import gzip
import hashlib
import re
import urllib.request
from pathlib import Path

VERSION = "v2026-08"
REPOSITORY = "Shopify/product-taxonomy"
RELEASE_URL = f"https://github.com/{REPOSITORY}/releases/download/{VERSION}"
SOURCE_URL = f"https://raw.githubusercontent.com/{REPOSITORY}/{VERSION}/data"

ENGLISH = (
    f"{RELEASE_URL}/categories.en.txt.gz",
    "afc8f21242527a209622302bd99e29efe8cc2521ae949104c2c0dc3f931e461a",
)
ROMANIAN = (
    f"{RELEASE_URL}/categories.ro-RO.txt.gz",
    "34811341b807cedeae915c12938e820b6a3cdbf203e51121b28cb8dc4d50fad8",
)
GOOGLE = (
    f"{SOURCE_URL}/integrations/google/2021-09-21/mappings/from_shopify.yml",
    "93a223a7ac687a78a0a1151d6e763d3dcfe43d4100cc0f225a2c30672e577903",
)

SCRIPT_DIR = Path(__file__).resolve().parent
MAPPINGS_FILE = SCRIPT_DIR / "category_mappings.csv"
MIGRATION_FILE = (
    SCRIPT_DIR.parent.parent / "src/main/resources/db/migration/V4__taxonomy.sql"
)
ROWS_PER_INSERT = 500

CATEGORY_LINE = re.compile(r"^gid://shopify/TaxonomyCategory/(\S+)\s+: (.+)$")
GOOGLE_RULE = re.compile(
    r"- input:\n    product_category_id: (\S+)\n"
    r"  output:\n    product_category_id:\n    - '(\d+)'\n(?!    - )"
)

SCHEMA = """\
CREATE TABLE taxonomy_categories (
    id VARCHAR(50) NOT NULL,
    parent_id VARCHAR(50),
    level INTEGER NOT NULL,
    name_ro VARCHAR(255) NOT NULL,
    name_en VARCHAR(255) NOT NULL,
    google_id VARCHAR(20),
    CONSTRAINT taxonomy_categories_pkey PRIMARY KEY (id),
    CONSTRAINT taxonomy_categories_parent_id_fkey FOREIGN KEY (parent_id) REFERENCES taxonomy_categories (id),
    CONSTRAINT taxonomy_categories_level_check CHECK (
        (level = 0 AND parent_id IS NULL) OR (level > 0 AND parent_id IS NOT NULL)
    )
);

CREATE INDEX idx_taxonomy_categories_parent_id ON taxonomy_categories (parent_id);

CREATE TABLE category_mappings (
    category_id VARCHAR(50) NOT NULL,
    searchable BOOLEAN DEFAULT TRUE NOT NULL,
    osm_tags VARCHAR(500) DEFAULT '' NOT NULL,
    places_types VARCHAR(255) DEFAULT '' NOT NULL,
    places_keywords VARCHAR(255) DEFAULT '' NOT NULL,
    CONSTRAINT category_mappings_pkey PRIMARY KEY (category_id),
    CONSTRAINT category_mappings_category_id_fkey FOREIGN KEY (category_id) REFERENCES taxonomy_categories (id),
    CONSTRAINT category_mappings_searchable_check CHECK (
        (searchable AND osm_tags <> '')
        OR (NOT searchable AND osm_tags = '' AND places_types = '' AND places_keywords = '')
    )
);
"""


def download(source):
    url, expected_hash = source
    with urllib.request.urlopen(url, timeout=60) as response:
        content = response.read()
    actual_hash = hashlib.sha256(content).hexdigest()
    if actual_hash != expected_hash:
        raise ValueError(f"Unexpected content at {url}: sha256 {actual_hash}")
    if url.endswith(".gz"):
        content = gzip.decompress(content)
    return content.decode("utf-8")


def parse_names(text):
    names = {}
    for line in text.splitlines():
        match = CATEGORY_LINE.match(line)
        if match:
            names[match[1]] = match[2].strip().split(" > ")[-1]
    return names


def parent_of(category_id):
    return category_id.rpartition("-")[0] or None


def build_categories(english, romanian, google):
    if english.keys() != romanian.keys():
        raise ValueError("The English and Romanian files have different categories")
    categories = []
    for category_id, name_en in english.items():
        parent_id = parent_of(category_id)
        if parent_id is not None and parent_id not in english:
            raise ValueError(f"Category {category_id} has no parent")
        categories.append((
            category_id,
            parent_id,
            category_id.count("-"),
            romanian[category_id],
            name_en,
            google.get(category_id),
        ))
    return sorted(categories, key=lambda category: category[2])


def read_mappings(category_ids):
    with MAPPINGS_FILE.open(encoding="utf-8", newline="") as file:
        rows = list(csv.DictReader(file))
    mapped_ids = [row["category_id"] for row in rows]
    if len(set(mapped_ids)) != len(mapped_ids):
        raise ValueError("A category is mapped twice")
    unknown = set(mapped_ids) - category_ids
    if unknown:
        raise ValueError(f"Unknown categories in the mapping: {sorted(unknown)}")
    unmapped = {i for i in category_ids if parent_of(i) is None} - set(mapped_ids)
    if unmapped:
        raise ValueError(f"Top level categories without a mapping: {sorted(unmapped)}")
    return [
        (
            row["category_id"],
            row["searchable"] == "true",
            row["osm_tags"],
            row["places_types"],
            row["places_keywords"],
        )
        for row in rows
    ]


def sql_value(value):
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, int):
        return str(value)
    return "'" + value.replace("'", "''") + "'"


def insert_statements(table, columns, rows):
    for start in range(0, len(rows), ROWS_PER_INSERT):
        values = ",\n".join(
            "    (" + ", ".join(map(sql_value, row)) + ")"
            for row in rows[start:start + ROWS_PER_INSERT]
        )
        yield f"INSERT INTO {table} ({', '.join(columns)}) VALUES\n{values};\n"


def main():
    parser = argparse.ArgumentParser(
        description=f"Generate the taxonomy migration from Shopify Standard Product Taxonomy {VERSION}."
    )
    parser.add_argument("--output", type=Path, default=MIGRATION_FILE)
    output = parser.parse_args().output

    categories = build_categories(
        parse_names(download(ENGLISH)),
        parse_names(download(ROMANIAN)),
        dict(GOOGLE_RULE.findall(download(GOOGLE))),
    )
    mappings = read_mappings({category[0] for category in categories})

    sections = [
        SCHEMA,
        *insert_statements(
            "taxonomy_categories",
            ("id", "parent_id", "level", "name_ro", "name_en", "google_id"),
            categories,
        ),
        *insert_statements(
            "category_mappings",
            ("category_id", "searchable", "osm_tags", "places_types", "places_keywords"),
            mappings,
        ),
    ]
    output.write_text("\n".join(sections), encoding="utf-8", newline="\n")
    print(f"{len(categories)} categories and {len(mappings)} mappings written to {output}")


if __name__ == "__main__":
    main()
