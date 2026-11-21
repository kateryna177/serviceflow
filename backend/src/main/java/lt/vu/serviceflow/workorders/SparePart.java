package lt.vu.serviceflow.workorders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An item of the spare parts stock. The stock can never become negative (a database CHECK enforces it). */
@Entity
@Table(name = "spare_part")
public class SparePart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(name = "stock_qty", nullable = false)
    private int stockQty;

    @Column(name = "min_stock", nullable = false)
    private int minStock;

    protected SparePart() {
        // required by JPA
    }

    public SparePart(String sku, String name, int stockQty, int minStock) {
        this.sku = sku;
        this.name = name;
        this.stockQty = stockQty;
        this.minStock = minStock;
    }

    public void update(String name, int minStock) {
        this.name = name;
        this.minStock = minStock;
    }

    /** Goods received from a supplier. Written-off stock goes through {@link SparePartRepository#writeOff}. */
    public void receive(int quantity) {
        this.stockQty += quantity;
    }

    /** At or below the reorder level. */
    public boolean isLow() {
        return stockQty <= minStock;
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public int getStockQty() { return stockQty; }
    public int getMinStock() { return minStock; }
}
